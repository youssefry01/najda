package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceApiException;
import com.najda.backend.device.api.DeviceStatusMapper;
import com.najda.backend.device.api.DeviceStatusResponse;
import com.najda.backend.device.model.Device;
import com.najda.backend.device.repository.DeviceRepository;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the kit's display shows: the state of the newest incident this device raised. */
@Service
public class DeviceStatusService {

    /** A closed incident stays visible to the device for this long, so the display can say "closed" before it clears. */
    private static final Duration CLOSED_VISIBLE_FOR = Duration.ofMinutes(10);

    private static final List<IncidentStatus> OPEN = List.of(IncidentStatus.NEW, IncidentStatus.AI_PROCESSED,
            IncidentStatus.DISPATCHER_REVIEW, IncidentStatus.ASSIGNED, IncidentStatus.IN_PROGRESS);

    private final DeviceRepository devices;
    private final IncidentRepository incidentRepository;
    private final MissionRepository missionRepository;
    private final Clock clock;

    public DeviceStatusService(DeviceRepository devices, IncidentRepository incidentRepository,
                               MissionRepository missionRepository, Clock clock) {
        this.devices = devices;
        this.incidentRepository = incidentRepository;
        this.missionRepository = missionRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DeviceStatusResponse status(Long deviceId) {
        Device device = devices.findById(deviceId)
                .orElseThrow(() -> new DeviceApiException(401, "BAD_SIGNATURE", "Request signature rejected."));

        int openCount = incidentRepository.findByDeviceIdAndStatusInOrderByCreatedAtDesc(deviceId, OPEN).size();
        DeviceStatusResponse.IncidentState state = incidentRepository.findFirstByDeviceIdOrderByCreatedAtDesc(deviceId)
                .flatMap(this::visibleState)
                .orElse(null);

        return new DeviceStatusResponse(clock.instant().getEpochSecond(), device.getStatus().name(),
                device.isTestMode(), state, openCount);
    }

    @SuppressWarnings("null")
    private Optional<DeviceStatusResponse.IncidentState> visibleState(Incident incident) {
        List<Mission> missions = missionRepository.findByIncidentId(incident.getId());
        List<MissionStatus> missionStatuses = missions.stream().map(Mission::getStatus).toList();

        if (!DeviceStatusMapper.isOpen(incident.getStatus()) && !closedRecently(incident, missions)) {
            return Optional.empty();
        }
        String state = DeviceStatusMapper.state(incident.getStatus(), missionStatuses);
        return Optional.of(new DeviceStatusResponse.IncidentState(
                incident.getId(), incident.getCategory().name(), state, null));
    }
    
    @SuppressWarnings("null")
    private boolean closedRecently(Incident incident, List<Mission> missions) {
        Instant closedAt = incident.getStatus() == IncidentStatus.CANCELLED
                ? incident.getCancelledAt()
                : missions.stream().map(Mission::getCompletedAt).filter(t -> t != null).max(Instant::compareTo).orElse(null);
        return closedAt != null && closedAt.isAfter(clock.instant().minus(CLOSED_VISIBLE_FOR));
    }
}