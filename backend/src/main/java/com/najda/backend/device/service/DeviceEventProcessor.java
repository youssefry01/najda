package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceApiException;
import com.najda.backend.device.api.DeviceEventPolicy;
import com.najda.backend.device.api.DeviceEventRequest;
import com.najda.backend.device.api.DeviceEventResponse;
import com.najda.backend.device.api.DeviceMessages;
import com.najda.backend.device.api.DevicePayloadParser;
import com.najda.backend.device.api.DeviceStatusMapper;
import com.najda.backend.device.model.Device;
import com.najda.backend.device.model.DeviceEvent;
import com.najda.backend.device.model.DeviceEventOutcome;
import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.device.repository.DeviceEventRepository;
import com.najda.backend.device.repository.DeviceRepository;
import com.najda.backend.incident.dto.DeviceIncidentCommand;
import com.najda.backend.incident.dto.DeviceSubmitResult;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.incident.service.IncidentService;
import com.najda.backend.notification.service.NotificationPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Processes ONE event in ONE transaction: the incident (if any), the stored event and the device's "last seen" either
 * all happen or none does. Never call it directly from a controller; {@link DeviceEventService} wraps it with the one
 * retry a concurrent duplicate needs.
 *
 * A DeviceApiException does not roll the transaction back: a refused event must still be stored, so that a retry gets
 * the same refusal instead of being processed again.
 */
@Service
public class DeviceEventProcessor {

    /** The same alert type from the same device is reported to people at most once in this period. */
    static final Duration ALERT_QUIET_PERIOD = Duration.ofMinutes(10);

    private static final int MAX_LABEL = 200;

    private final DeviceRepository devices;
    private final DeviceEventRepository events;
    private final DeviceHeartbeatService heartbeats;
    private final IncidentService incidents;
    private final IncidentRepository incidentRepository;
    private final MissionRepository missionRepository;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public DeviceEventProcessor(DeviceRepository devices, DeviceEventRepository events,
                                DeviceHeartbeatService heartbeats, IncidentService incidents,
                                IncidentRepository incidentRepository, MissionRepository missionRepository,
                                NotificationPublisher notifications, Clock clock) {
        this.devices = devices;
        this.events = events;
        this.heartbeats = heartbeats;
        this.incidents = incidents;
        this.incidentRepository = incidentRepository;
        this.missionRepository = missionRepository;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional(noRollbackFor = DeviceApiException.class)
    public DeviceEventResponse processOnce(Long deviceId, DeviceEventRequest event) {
        Device device = devices.findById(deviceId)
                .orElseThrow(() -> new DeviceApiException(401, "BAD_SIGNATURE", "Request signature rejected."));
        heartbeats.markSeen(device, event.battery(), event.rssi(), event.firmware());

        Optional<DeviceEvent> stored = events.findByDeviceIdAndEventId(deviceId, event.eventId());
        if (stored.isPresent()) {
            return replay(stored.get());
        }

        DeviceEventPolicy.Decision decision = DeviceEventPolicy.decide(
                device.getStatus(), device.isTestMode(), device.allowedCategorySet(), event.type(), event.category());

        return switch (decision.action()) {
            case RECORD_ONLY -> recordOnly(device, event, decision.detail());
            case REJECT_CATEGORY -> reject(device, event, decision.detail());
            case OPEN_INCIDENT -> openIncident(device, event);
            case CANCEL_INCIDENT -> cancelIncident(device, event);
            case RECORD_ALERT -> recordAlert(device, event);
        };
    }

    // ---- the five outcomes ---------------------------------------------------------------------------------------

    private DeviceEventResponse recordOnly(Device device, DeviceEventRequest event, String detail) {
        save(device, event, DeviceEventOutcome.TEST, detail, null);
        return response("TEST_OK", event, null);
    }

    private DeviceEventResponse reject(Device device, DeviceEventRequest event, String code) {
        save(device, event, DeviceEventOutcome.REJECTED, code, null);
        throw DeviceApiException.fromStoredCode(code);
    }

    private DeviceEventResponse openIncident(Device device, DeviceEventRequest event) {
        IncidentCategory category = event.category();
        String inputLabel = event.inputId() == null ? null : device.getInputLabels().get(event.inputId());

        String label = device.displayLabel();
        if (inputLabel != null && !inputLabel.isBlank()) {
            label = truncate(label + " (" + inputLabel + ")", MAX_LABEL);
        }

        DeviceIncidentCommand command = new DeviceIncidentCommand(
                device.getResponsibleUser().getId(),
                device.getId(),
                label,
                category,
                device.getLatitude(),
                device.getLongitude(),
                device.getAddress(),
                DeviceMessages.triggerType(event.type()),
                DevicePayloadParser.readingsJson(event.readings()),
                DeviceMessages.incidentText(event.type(), category, device.getName(), device.locationLabel(),
                        inputLabel, event.readings()),
                event.eventId());

        DeviceSubmitResult result = incidents.submitFromDevice(command);
        Long incidentId = result.incident().id();
        if (result.created()) {
            save(device, event, DeviceEventOutcome.INCIDENT_CREATED, null, incidentId);
            return response("ACCEPTED", event, incidentId);
        }
        save(device, event, DeviceEventOutcome.ALREADY_ACTIVE, null, incidentId);
        return response("ALREADY_ACTIVE", event, incidentId);
    }

    @SuppressWarnings("null")
    private DeviceEventResponse cancelIncident(Device device, DeviceEventRequest event) {
        Optional<DeviceEvent> target = events.findByDeviceIdAndEventId(device.getId(), event.cancelsEventId());
        Optional<Incident> incident = target.map(DeviceEvent::getIncidentId).flatMap(incidentRepository::findById);
        if (incident.isEmpty()) {
            return reject(device, event, "EVENT_NOT_FOUND");
        }
        Long incidentId = incident.get().getId();

        // Already cancelled: answer as if it just was, so a retried cancel is harmless.
        boolean alreadyCancelled = incident.get().getStatus() == com.najda.backend.incident.model.IncidentStatus.CANCELLED;
        if (!alreadyCancelled) {
            // The same two rules the incident module enforces, checked here so that a refusal never has to travel as
            // an exception through the incident module's transaction (that would doom this one).
            boolean open = DeviceStatusMapper.isOpen(incident.get().getStatus());
            boolean unitOnScene = missionRepository.findByIncidentId(incidentId).stream()
                    .anyMatch(m -> m.getStatus() == MissionStatus.ARRIVED || m.getStatus() == MissionStatus.COMPLETED);
            if (!open || unitOnScene) {
                return reject(device, event, "CANCEL_NOT_ALLOWED");
            }
            incidents.cancelFromDevice(device.getId(), incidentId);
        }
        save(device, event, DeviceEventOutcome.INCIDENT_CANCELLED, null, incidentId);
        return response("CANCELLED", event, incidentId);
    }

    private DeviceEventResponse recordAlert(Device device, DeviceEventRequest event) {
        Instant since = clock.instant().minus(ALERT_QUIET_PERIOD);
        boolean alreadyReported = events.existsByDeviceIdAndEventTypeAndOutcomeAndDetailIsNullAndReceivedAtAfter(
                device.getId(), event.type(), DeviceEventOutcome.RECORDED, since);
        if (alreadyReported) {
            save(device, event, DeviceEventOutcome.RECORDED, "ALERT_ALREADY_REPORTED", null);
        } else {
            save(device, event, DeviceEventOutcome.RECORDED, null, null);
            notifications.deviceAlert(device.getId(), device.getResponsibleUser().getId(), device.displayLabel(),
                    event.type().name());
        }
        return response("RECORDED", event, null);
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    /** Answers a retried event from what was stored the first time. */
    private DeviceEventResponse replay(DeviceEvent stored) {
        String status = switch (stored.getOutcome()) {
            case REJECTED -> throw DeviceApiException.fromStoredCode(stored.getDetail());
            case INCIDENT_CREATED -> "ACCEPTED";
            case ALREADY_ACTIVE -> "ALREADY_ACTIVE";
            case INCIDENT_CANCELLED -> "CANCELLED";
            case TEST -> "TEST_OK";
            case RECORDED -> "RECORDED";
        };
        return new DeviceEventResponse(status, stored.getEventId(), stored.getIncidentId(), true,
                clock.instant().getEpochSecond());
    }

    private DeviceEventResponse response(String status, DeviceEventRequest event, Long incidentId) {
        return new DeviceEventResponse(status, event.eventId(), incidentId, false, clock.instant().getEpochSecond());
    }

    private void save(Device device, DeviceEventRequest event, DeviceEventOutcome outcome, String detail, Long incidentId) {
        Instant now = clock.instant();
        DeviceEvent row = new DeviceEvent();
        row.setDeviceId(device.getId());
        row.setEventId(event.eventId());
        row.setEventType(event.type());
        row.setCategory(event.category());
        row.setInputId(event.inputId());
        row.setTriggeredAt(event.triggeredAt() == null || event.triggeredAt() == 0
                ? now : Instant.ofEpochSecond(event.triggeredAt()));
        row.setReceivedAt(now);
        row.setSeq(event.seq());
        row.setReadings(DevicePayloadParser.readingsJson(event.readings()));
        row.setBatteryPercent(event.battery());
        row.setRssi(event.rssi());
        row.setFirmwareVersion(event.firmware());
        row.setOutcome(outcome);
        row.setDetail(detail);
        row.setIncidentId(incidentId);
        row.setCancelsEventId(event.type() == DeviceEventType.CANCEL ? event.cancelsEventId() : null);
        events.save(row);
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}