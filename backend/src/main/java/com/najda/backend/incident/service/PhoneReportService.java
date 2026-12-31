package com.najda.backend.incident.service;

import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.ResourceNotFoundException;
import com.najda.backend.geo.GeoDistance;
import com.najda.backend.incident.ai.IncidentAiEvents;
import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.NearbyIncidentResponse;
import com.najda.backend.incident.dto.PhoneReportRequest;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentMedia;
import com.najda.backend.incident.model.IncidentSource;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.LocationSource;
import com.najda.backend.incident.model.MediaType;
import com.najda.backend.incident.model.ReportedFor;
import com.najda.backend.incident.ownership.IncidentOwnership;
import com.najda.backend.incident.repository.IncidentMediaRepository;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.user.model.User;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emergencies reported by phone and written down by a dispatcher, for callers without an account.
 *
 * From here on it is an incident like any other. What differs: there is no citizen to notify, chat with or share a
 * medical profile from, and the rules that protect the app from misuse (identity check, distance between pin and
 * phone, waiting time) do not apply, because a dispatcher vouches for the report.
 */
@Service
public class PhoneReportService {

    private static final double NEARBY_METERS = 1_000;
    private static final int MAX_NEARBY = 5;
    private static final List<IncidentStatus> OPEN = List.of(
            IncidentStatus.NEW, IncidentStatus.AI_PROCESSED, IncidentStatus.DISPATCHER_REVIEW,
            IncidentStatus.ASSIGNED, IncidentStatus.IN_PROGRESS);

    private final IncidentRepository incidentRepository;
    private final IncidentMediaRepository mediaRepository;
    private final IncidentLocationPolicy locationPolicy;
    private final ReverseGeocodingService geocoding;
    private final IncidentMapper mapper;
    private final IncidentEventPublisher liveUpdates;
    private final NotificationPublisher notifications;
    private final ApplicationEventPublisher events;
    private final IncidentOwnership ownership;
    private final IncidentTimeline timeline;

    public PhoneReportService(IncidentRepository incidentRepository, IncidentMediaRepository mediaRepository,
                              IncidentLocationPolicy locationPolicy, ReverseGeocodingService geocoding,
                              IncidentMapper mapper, IncidentEventPublisher liveUpdates,
                              NotificationPublisher notifications, ApplicationEventPublisher events,
                              IncidentOwnership ownership, IncidentTimeline timeline) {
        this.incidentRepository = incidentRepository;
        this.mediaRepository = mediaRepository;
        this.locationPolicy = locationPolicy;
        this.geocoding = geocoding;
        this.mapper = mapper;
        this.liveUpdates = liveUpdates;
        this.notifications = notifications;
        this.events = events;
        this.ownership = ownership;
        this.timeline = timeline;
    }

    @Transactional
    public IncidentResponse create(User dispatcher, PhoneReportRequest request) {
        Optional<IncidentResponse> alreadyCreated = findByRequestId(dispatcher, request.clientRequestId());
        if (alreadyCreated.isPresent()) {
            return alreadyCreated.get();
        }

        Incident incident = new Incident();
        incident.setSource(IncidentSource.PHONE_CALL);
        incident.setReportedBy(dispatcher);
        incident.setClientRequestId(request.clientRequestId());
        incident.setLocationSource(LocationSource.DISPATCHER_PIN);
        incident.setStatus(IncidentStatus.NEW);
        incident.setReportedFor(ReportedFor.OTHER);
        write(incident, request);
        incidentRepository.save(incident);

        IncidentMedia message = new IncidentMedia();
        message.setIncident(incident);
        message.setMediaType(MediaType.TEXT);
        message.setTextContent(request.description().strip());
        mediaRepository.save(message);

        timeline.record(incident, IncidentEventType.REPORTED, dispatcher, Map.of("source", incident.getSource().name()));
        ownership.requireOwner(incident, dispatcher.getId());   // whoever took the call handles it
        announce(incident);
        notifications.incidentSubmitted(incident);
        return mapper.toResponse(incident);
    }

    /** The report this dispatcher already created with this request id, if there is one. */
    @Transactional(readOnly = true)
    public Optional<IncidentResponse> findByRequestId(User dispatcher, String clientRequestId) {
        return incidentRepository.findByReportedByIdAndClientRequestId(dispatcher.getId(), clientRequestId).map(mapper::toResponse);
    }

    /** Corrects a phone report while it is open: callers remember more, or name the wrong street first. */
    @Transactional
    public IncidentResponse update(User dispatcher, Long incidentId, PhoneReportRequest request) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        if (incident.getSource() != IncidentSource.PHONE_CALL) {
            throw new ConflictException("Only a phone report can be edited by dispatch");
        }
        if (!OPEN.contains(incident.getStatus())) {
            throw new ConflictException("This incident is closed and can no longer be edited");
        }
        ownership.requireOwner(incident, dispatcher.getId());
        write(incident, request);
        incidentRepository.save(incident);
        timeline.record(incident, IncidentEventType.EDITED, dispatcher);
        mediaRepository.findByIncidentId(incidentId).stream()
                .filter(media -> media.getMediaType() == MediaType.TEXT)
                .findFirst()
                .ifPresent(message -> message.setTextContent(request.description().strip()));

        announce(incident);
        return mapper.toResponse(incident);
    }

    /** Open incidents around a point, closest first, so the same event is not filed twice. */
    @Transactional(readOnly = true)
    public List<NearbyIncidentResponse> nearby(double latitude, double longitude) {
        return incidentRepository.findByStatusInOrderByCreatedAtAsc(OPEN).stream()
                .map(incident -> toNearby(incident, latitude, longitude))
                .filter(found -> found.distanceMeters() <= NEARBY_METERS)
                .sorted(Comparator.comparingLong(NearbyIncidentResponse::distanceMeters))
                .limit(MAX_NEARBY)
                .toList();
    }

    private void write(Incident incident, PhoneReportRequest request) {
        locationPolicy.requireInEgypt(request.latitude(), request.longitude());
        incident.setCategory(request.category());
        incident.setCallerName(blankToNull(request.callerName()));
        incident.setCallerPhone(blankToNull(request.callerPhone()));
        incident.setLatitude(request.latitude());
        incident.setLongitude(request.longitude());
        incident.setAddress(blankToNull(request.address()));
        incident.setInjuredCount(request.injuredCount());
    }

    private void announce(Incident incident) {
        if (incident.getAddress() == null) {
            geocoding.resolveAsync(incident.getId(), incident.getLatitude(), incident.getLongitude(), incidentRepository);
        }
        events.publishEvent(new IncidentAiEvents.EvidenceChanged(incident.getId()));
        liveUpdates.notifyIncidentsChanged();
    }

    private NearbyIncidentResponse toNearby(Incident incident, double latitude, double longitude) {
        double meters = GeoDistance.meters(latitude, longitude, incident.getLatitude(), incident.getLongitude());
        String message = meters > NEARBY_METERS ? null : mediaRepository.findByIncidentId(incident.getId()).stream()
                .filter(media -> media.getMediaType() == MediaType.TEXT)
                .map(IncidentMedia::getTextContent)
                .findFirst().orElse(null);
        return new NearbyIncidentResponse(incident.getId(), incident.getCategory(), incident.getStatus(),
                incident.getAddress(), message, Math.round(meters), incident.getCreatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
