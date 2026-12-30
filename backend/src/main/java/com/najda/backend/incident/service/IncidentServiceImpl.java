package com.najda.backend.incident.service;

import org.springframework.context.ApplicationEventPublisher;

import com.najda.backend.incident.ownership.IncidentOwnership;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.incident.ai.IncidentAiEvents;
import com.najda.backend.exceptions.ResourceNotFoundException;
import com.najda.backend.incident.dto.IncidentMediaResponse;
import com.najda.backend.incident.dto.AiTriageResponse;
import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.SubmitIncidentRequest;
import com.najda.backend.incident.dto.DeviceIncidentCommand;
import com.najda.backend.incident.dto.DeviceIncidentInfo;
import com.najda.backend.incident.dto.DeviceSubmitResult;
import com.najda.backend.incident.model.IncidentSource;
import com.najda.backend.incident.model.LocationSource;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentMedia;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.MediaType;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.model.ReportedFor;
import com.najda.backend.incident.repository.IncidentMediaRepository;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionParticipantRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.unit.repository.ResponseUnitRepository;
import com.najda.backend.unit.model.ResponseUnit;
import com.najda.backend.unit.model.UnitStatus;
import com.najda.backend.incident.repository.ChatMessageRepository;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import com.najda.backend.user.service.MedicalProfileService;
import com.najda.backend.incident.model.CancellationCategory;
import com.najda.backend.audit.model.AuditLog;
import com.najda.backend.audit.repository.AuditLogRepository;
import com.najda.backend.incident.model.FalseReportType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class IncidentServiceImpl implements IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentServiceImpl.class);

    /** Shape of a client request id: a UUID or any random token of 8-64 URL-safe characters. */
    private static final Pattern CLIENT_REQUEST_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private static final List<IncidentStatus> OPEN_STATUSES = List.of(
        IncidentStatus.NEW, IncidentStatus.AI_PROCESSED, IncidentStatus.DISPATCHER_REVIEW);

    private static final List<IncidentStatus> ACTIVE_STATUSES = List.of(
        IncidentStatus.NEW, IncidentStatus.AI_PROCESSED, IncidentStatus.DISPATCHER_REVIEW,
        IncidentStatus.ASSIGNED, IncidentStatus.IN_PROGRESS);

    private static final int MAX_CANCELLATION_DETAILS = 255;
    private static final int MAX_INJURED = 999;

    /** Far above what any client allows. Longer text is shortened, never refused: a report must always get through. */
    private static final int MAX_MESSAGE = 5_000;

    private static final List<String> DISPATCH_ROLES = List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN");
    private static final List<String> ADMIN_ROLES = List.of("ADMIN", "SUPER_ADMIN");

    private final IncidentRepository incidentRepository;
    private final IncidentMediaRepository incidentMediaRepository;
    private final MissionRepository missionRepository;
    private final MissionParticipantRepository missionParticipantRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final ResponseUnitRepository responseUnitRepository;
    private final ReverseGeocodingService reverseGeocodingService;
    private final SupabaseStorageService supabaseStorageService;
    private final IncidentEventPublisher incidentEventPublisher;
    private final IncidentMapper incidentMapper;
    private final IncidentOwnership incidentOwnership;
    private final IncidentTimeline timeline;
    private final MissionService missionService;
    private final MissionEventPublisher missionEventPublisher;
    private final AuditLogRepository auditLogRepository;
    private final MedicalProfileService medicalProfileService;
    private final IncidentLocationPolicy locationPolicy;

    private final NotificationPublisher notificationPublisher;
    private final CallerTrustService callerTrustService;

    public IncidentServiceImpl(
            IncidentRepository incidentRepository,
            IncidentMediaRepository incidentMediaRepository,
            MissionRepository missionRepository,
            MissionParticipantRepository missionParticipantRepository,
            ChatMessageRepository chatMessageRepository,
            UserRepository userRepository,
            ApplicationEventPublisher events,
            ResponseUnitRepository responseUnitRepository,
            ReverseGeocodingService reverseGeocodingService,
            SupabaseStorageService supabaseStorageService,
            IncidentEventPublisher incidentEventPublisher,
            IncidentMapper incidentMapper,
            IncidentOwnership incidentOwnership,
            IncidentTimeline timeline,
            MissionService missionService,
            MissionEventPublisher missionEventPublisher,
            AuditLogRepository auditLogRepository,
            IncidentLocationPolicy locationPolicy,
            MedicalProfileService medicalProfileService,
            NotificationPublisher notificationPublisher,
            CallerTrustService callerTrustService) {
        this.incidentRepository = incidentRepository;
        this.incidentMediaRepository = incidentMediaRepository;
        this.missionRepository = missionRepository;
        this.missionParticipantRepository = missionParticipantRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.userRepository = userRepository;
        this.events = events;
        this.responseUnitRepository = responseUnitRepository;
        this.reverseGeocodingService = reverseGeocodingService;
        this.supabaseStorageService = supabaseStorageService;
        this.incidentEventPublisher = incidentEventPublisher;
        this.incidentMapper = incidentMapper;
        this.incidentOwnership = incidentOwnership;
        this.timeline = timeline;
        this.missionService = missionService;
        this.missionEventPublisher = missionEventPublisher;
        this.auditLogRepository = auditLogRepository;
        this.locationPolicy = locationPolicy;
        this.medicalProfileService = medicalProfileService;
        this.notificationPublisher = notificationPublisher;
        this.callerTrustService = callerTrustService;
    }

    @Override
    public List<IncidentResponse> getAll() {
        return incidentRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream().map(incidentMapper::toResponse).toList();
    }

    @Override
    @Transactional
    public IncidentResponse submit(Long citizenId, SubmitIncidentRequest request) {
        String clientRequestId = normalizeClientRequestId(request.clientRequestId());

        // Idempotent replay: this report was already created by an earlier attempt whose
        // response never reached the client. Hand back that incident -- before any rule
        // that would now (rightly) reject a second submission, and with no side effects.
        if (clientRequestId != null) {
            Optional<Incident> existing = incidentRepository.findByCitizenIdAndClientRequestId(citizenId, clientRequestId);
            if (existing.isPresent()) {
                log.info("Replayed submit for citizen {} (clientRequestId {}) -> incident {}",
                        citizenId, clientRequestId, existing.get().getId());
                return incidentMapper.toResponse(existing.get());
            }
        }

        if (request.category() == null) {
            throw new IllegalArgumentException("Please choose the type of emergency");
        }
        locationPolicy.validate(request);

        User citizen = userRepository.findById(citizenId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Incidents a registered device raised under this person's name don't count: a kit alarm must never stop
        // its responsible person from reporting their own emergency.
        boolean hasActiveIncident = incidentRepository.findByCitizenId(citizen.getId()).stream()
                .anyMatch(i -> i.getDeviceId() == null && ACTIVE_STATUSES.contains(i.getStatus()));

        if (hasActiveIncident) {
            throw new ConflictException("You already have an active emergency. You can't submit another until it's resolved.");
        }
        
        callerTrustService.requireNotCoolingDown(citizen.getId());

        Incident incident = new Incident();
        incident.setCitizen(citizen);
        incident.setClientRequestId(clientRequestId);
        incident.setCategory(request.category());
        incident.setLatitude(request.latitude());
        incident.setLongitude(request.longitude());
        incident.setLocationSource(request.locationSource());
        incident.setInjuredCount(request.injuredCount() == null ? 0 : Math.clamp(request.injuredCount(), 0, MAX_INJURED));
        incident.setStatus(IncidentStatus.NEW);
        
        // Server-side rule, whatever the client sent: someone else's emergency NEVER carries the reporter's medical profile.
        boolean forSelf = request.reportedFor() != ReportedFor.OTHER;
        incident.setReportedFor(forSelf ? ReportedFor.SELF : ReportedFor.OTHER);
        boolean wantsToShare = request.shareMedicalProfile() == null || request.shareMedicalProfile();
        incident.setShareMedicalProfile(forSelf && wantsToShare && medicalProfileService.sharesWithResponders(citizenId));

        incidentRepository.save(incident);

        reverseGeocodingService.resolveAsync(incident.getId(), incident.getLatitude(), incident.getLongitude(), incidentRepository);

        if (request.textMessage() != null && !request.textMessage().isBlank()) {
            IncidentMedia textMessage = new IncidentMedia();
            textMessage.setIncident(incident);
            textMessage.setMediaType(MediaType.TEXT);
            textMessage.setTextContent(limited(request.textMessage()));
            incidentMediaRepository.save(textMessage);
        }

        // Handled only after this transaction commits, so the analysis always sees the saved message. Voice notes
        // and videos arrive later through IncidentMediaService and trigger their own re-analysis.
        events.publishEvent(new IncidentAiEvents.EvidenceChanged(incident.getId()));
        timeline.record(incident, IncidentEventType.REPORTED, incident.getDeviceId() == null ? incident.getCitizen() : null,
                Map.of("source", incident.getSource().name()));

        IncidentResponse response = incidentMapper.toResponse(incident);
        incidentEventPublisher.notifyIncidentsChanged();
        notificationPublisher.incidentSubmitted(incident);
        return response;
    }

    @Override
    @Transactional
    public DeviceSubmitResult submitFromDevice(DeviceIncidentCommand command) {
        // One open incident per device and category: a second press, or a retry, gets the existing one back.
        Optional<Incident> open = incidentRepository.findByDeviceIdAndCategoryAndStatusIn(
                command.deviceId(), command.category(), ACTIVE_STATUSES);
        if (open.isPresent()) {
            return new DeviceSubmitResult(incidentMapper.toResponse(open.get()), false);
        }

        // Idempotent replay of the same device event (the client request id is the device event id).
        String clientRequestId = normalizeClientRequestId(command.clientRequestId());
        if (clientRequestId != null) {
            Optional<Incident> replay = incidentRepository
                    .findByCitizenIdAndClientRequestId(command.responsibleUserId(), clientRequestId);
            if (replay.isPresent()) {
                return new DeviceSubmitResult(incidentMapper.toResponse(replay.get()), false);
            }
        }

        User responsible = userRepository.findById(command.responsibleUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Incident incident = new Incident();
        incident.setCitizen(responsible);
        incident.setClientRequestId(clientRequestId);
        incident.setSource(IncidentSource.SENSOR_DEVICE);
        incident.setDeviceId(command.deviceId());
        incident.setDeviceLabel(command.deviceLabel());
        incident.setDeviceTriggerType(command.triggerType());
        incident.setDeviceReadings(command.readingsJson());
        incident.setCategory(command.category());
        incident.setLatitude(command.latitude());
        incident.setLongitude(command.longitude());
        incident.setLocationSource(LocationSource.FIXED_INSTALLATION);
        incident.setInjuredCount(0);
        incident.setStatus(IncidentStatus.NEW);
        // The emergency is about people at the site, never about the responsible person: so responders are told it
        // was reported for someone else, and that person's medical profile is never shared.
        incident.setReportedFor(ReportedFor.OTHER);
        incident.setShareMedicalProfile(false);
        boolean hasAddress = command.address() != null && !command.address().isBlank();
        if (hasAddress) {
            incident.setAddress(command.address().trim());
        }

        incidentRepository.save(incident);

        // The registered address is exact; only look one up when the device has none.
        if (!hasAddress) {
            reverseGeocodingService.resolveAsync(
                    incident.getId(), incident.getLatitude(), incident.getLongitude(), incidentRepository);
        }

        if (command.message() != null && !command.message().isBlank()) {
            IncidentMedia textMessage = new IncidentMedia();
            textMessage.setIncident(incident);
            textMessage.setMediaType(MediaType.TEXT);
            textMessage.setTextContent(command.message());
            incidentMediaRepository.save(textMessage);
        }

        events.publishEvent(new IncidentAiEvents.EvidenceChanged(incident.getId()));
        timeline.record(incident, IncidentEventType.REPORTED, incident.getDeviceId() == null ? incident.getCitizen() : null,
                Map.of("source", incident.getSource().name()));

        IncidentResponse response = incidentMapper.toResponse(incident);
        incidentEventPublisher.notifyIncidentsChanged();
        notificationPublisher.incidentSubmitted(incident);
        return new DeviceSubmitResult(response, true);
    }

    @Override
    @Transactional
    public IncidentResponse cancelFromDevice(Long deviceId, Long incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        if (incident.getDeviceId() == null || !incident.getDeviceId().equals(deviceId)) {
            throw new IllegalArgumentException("This incident was not raised by this device");
        }
        // Filed under the responsible person, so the normal cancel rules apply unchanged (refused once a unit arrived).
        return cancel(incident.getCitizen().getId(), incidentId, CancellationCategory.SUBMITTED_BY_MISTAKE,
                "Cancelled from the device");
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IncidentResponse> findByClientRequestId(Long citizenId, String clientRequestId) {
        String normalized = normalizeClientRequestId(clientRequestId);
        if (normalized == null) {
            return Optional.empty();
        }
        return incidentRepository.findByCitizenIdAndClientRequestId(citizenId, normalized).map(incidentMapper::toResponse);
    }

    private static String limited(String message) {
        return message.length() <= MAX_MESSAGE ? message : message.substring(0, MAX_MESSAGE);
    }

    private static String normalizeClientRequestId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!CLIENT_REQUEST_ID.matcher(value).matches()) {
            throw new IllegalArgumentException("clientRequestId must be 8-64 characters: letters, digits, '-' or '_'");
        }
        return value;
    }

    @Override
    @Transactional
    public IncidentResponse updateInjuredCount(Long callerId, Long incidentId, Integer injuredCount) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        if (!mayActAsReporter(callerId, incident)) {
            throw new IllegalArgumentException("Only the citizen who submitted this incident can edit it");
        }
        if (!ACTIVE_STATUSES.contains(incident.getStatus())) {
            throw new ConflictException("This incident is closed -- injured count can no longer be edited");
        }
        if (injuredCount == null || injuredCount < 0 || injuredCount > MAX_INJURED) {
            throw new IllegalArgumentException("Injured count must be between 0 and " + MAX_INJURED);
        }

        incident.setInjuredCount(injuredCount);
        IncidentResponse response = incidentMapper.toResponse(incidentRepository.save(incident));
        incidentEventPublisher.notifyIncidentsChanged();
        return response;
    }

    @Override
    @Transactional
    public IncidentResponse cancel(Long citizenId, Long incidentId, CancellationCategory category, String details) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        if (!mayActAsReporter(citizenId, incident)) {
            throw new IllegalArgumentException("Only the citizen who submitted this incident can cancel it");
        }
        if (!ACTIVE_STATUSES.contains(incident.getStatus())) {
            throw new ConflictException("This incident is already closed");
        }

        if (category == null) {
            throw new IllegalArgumentException("Please choose a reason for cancelling");
        }
        String note = details == null || details.isBlank() ? null : details.trim();
        if (category == CancellationCategory.OTHER && note == null) {
            throw new IllegalArgumentException("Please explain why you are cancelling");
        }
        if (note != null && note.length() > MAX_CANCELLATION_DETAILS) {
            throw new IllegalArgumentException("Details must be " + MAX_CANCELLATION_DETAILS + " characters or fewer");
        }

        if (hasUnitOnScene(incidentId)) {
            throw new ConflictException("Cannot cancel -- a unit has already arrived on scene");
        }

        if (incident.getSource() == IncidentSource.PHONE_CALL) {
            incidentOwnership.requireOwner(incident, citizenId);
        }

        // Stand down every unit that was offered or already heading out, and free it up again.
        missionService.cancelOpenMissionsForIncident(incidentId);

        incident.setStatus(IncidentStatus.CANCELLED);
        incident.setCancellationCategory(category);
        incident.setCancellationReason(note);
        incident.setCancelledBy(userRepository.getReferenceById(citizenId));
        timeline.record(incident, IncidentEventType.CANCELLED, incident.getCancelledBy(), Map.of("reason", category.name()));
        incident.setCancelledAt(Instant.now());
        incidentRepository.save(incident);

        IncidentResponse response = incidentMapper.toResponse(incident);
        incidentEventPublisher.notifyIncidentsChanged();
        notificationPublisher.incidentCancelledByCitizen(incident);
        return response;
    }

    @Override
    @Transactional
    public IncidentResponse completeIncident(Long callerId, Long incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        if (incident.getStatus() == IncidentStatus.RESOLVED || incident.getStatus() == IncidentStatus.CANCELLED) {
            throw new ConflictException("This incident is already " + incident.getStatus());
        }

        User caller = userRepository.findById(callerId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean isDispatcherOrAdmin = caller.getRole() != null
                && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN").contains(caller.getRole().getRoleName().toUpperCase());
        if (!isDispatcherOrAdmin) {
            throw new IllegalArgumentException("Only a dispatcher or admin can mark the whole incident complete");
        }

        incidentOwnership.requireOwner(incident, callerId);

        for (Mission mission : missionRepository.findByIncidentId(incidentId)) {
            if (!IncidentLifecycle.ENDED.contains(mission.getStatus())) {
                mission.setStatus(MissionStatus.COMPLETED);
                mission.setCompletedAt(Instant.now());
                missionRepository.save(mission);

                ResponseUnit unit = mission.getUnit();
                unit.setStatus(UnitStatus.AVAILABLE);
                responseUnitRepository.save(unit);
            }
        }

        incident.setStatus(IncidentStatus.RESOLVED);
        timeline.record(incident, IncidentEventType.RESOLVED, caller);
        IncidentResponse response = incidentMapper.toResponse(incidentRepository.save(incident));
        missionEventPublisher.notifyMissionChanged(incidentId);
        incidentEventPublisher.notifyIncidentsChanged();
        notificationPublisher.incidentResolved(incident);
        return response;
    }

    @Override
    public List<IncidentResponse> getQueue() {
        return incidentRepository.findByStatusInOrderByCreatedAtAsc(OPEN_STATUSES)
                .stream().map(incidentMapper::toResponse).toList();
    }

    @Override
    public List<IncidentResponse> getActive() {
        return incidentRepository.findByStatusInOrderByCreatedAtAsc(ACTIVE_STATUSES)
                .stream().map(incidentMapper::toResponse).toList();
    }

    @Override
    public List<IncidentResponse> getMine(Long citizenId) {
        return incidentRepository.findByCitizenIdOrderByCreatedAtDesc(citizenId)
                .stream().map(incidentMapper::toResponse).toList();
    }

    @Override
    public IncidentResponse getById(Long callerId, Long incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        requireCanView(callerId, incident);

        return incidentMapper.toResponse(incident);
    }

    @Override
    @Transactional
    public IncidentResponse markDuplicate(Long callerId, Long incidentId, Long canonicalIncidentId) {
        User caller = userRepository.findById(callerId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean isDispatcherOrAdmin = caller.getRole() != null
                && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN").contains(caller.getRole().getRoleName().toUpperCase());
        if (!isDispatcherOrAdmin) {
            throw new IllegalArgumentException("Only a dispatcher or admin can mark an incident as a duplicate");
        }
        if (canonicalIncidentId == null) {
            throw new IllegalArgumentException("Please choose the original incident");
        }
        if (incidentId.equals(canonicalIncidentId)) {
            throw new IllegalArgumentException("An incident cannot be marked a duplicate of itself");
        }

        Incident incident = incidentRepository.findById(incidentId).orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        Incident canonical = incidentRepository.findById(canonicalIncidentId).orElseThrow(() -> new ResourceNotFoundException("Canonical incident not found"));

        if (!ACTIVE_STATUSES.contains(incident.getStatus())) {
            throw new ConflictException("This incident is already closed");
        }
        if (canonical.getStatus() == IncidentStatus.CANCELLED) {
            throw new ConflictException("Incident #" + canonicalIncidentId + " is cancelled -- choose the one that is being handled");
        }
        if (hasUnitOnScene(incidentId)) {
            throw new ConflictException("A unit is already on scene -- complete this incident instead of closing it as a duplicate");
        }

        incidentOwnership.requireOwner(incident, callerId);

        // Free every unit sent to the duplicate: the original incident has its own.
        missionService.cancelOpenMissionsForIncident(incidentId);

        incident.setDuplicateOf(canonical);
        incident.setStatus(IncidentStatus.CANCELLED);
        incident.setCancellationReason("Duplicate of incident #" + canonicalIncidentId);
        incident.setCancelledBy(caller);
        incident.setCancelledAt(Instant.now());
        timeline.record(incident, IncidentEventType.MARKED_DUPLICATE, caller, Map.of("of", String.valueOf(canonicalIncidentId)));

        IncidentResponse response = incidentMapper.toResponse(incidentRepository.save(incident));
        incidentEventPublisher.notifyIncidentsChanged();
        notificationPublisher.incidentClosedAsDuplicate(incident);
        return response;
    }

    @Override
    @Transactional
    public IncidentResponse markFalseReport(Long callerId, Long incidentId, FalseReportType type) {
        User caller = requireAnyRole(callerId, DISPATCH_ROLES, "Only a dispatcher or admin can mark a false report");
        if (type == null) {
            throw new IllegalArgumentException("Please choose the type of false report");
        }

        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        if (incident.getFalseReportType() != null) {
            throw new ConflictException("This incident is already marked as a false report");
        }

        incidentOwnership.requireOwner(incident, callerId);

        incident.setFalseReportType(type);
        incident.setFalseReportMarkedAt(Instant.now());
        incident.setFalseReportMarkedBy(caller);

        // Stand the response down only while it's still pointless to continue: a unit that has already
        // arrived finishes as normal, and a closed incident is just reclassified.
        boolean unitOnScene = hasUnitOnScene(incidentId);
        final IncidentStatus statusBefore = incident.getStatus();
        if (ACTIVE_STATUSES.contains(incident.getStatus()) && !unitOnScene) {
            missionService.cancelOpenMissionsForIncident(incidentId);
            incident.setStatus(IncidentStatus.CANCELLED);
            incident.setCancelledBy(caller);
            incident.setCancelledAt(Instant.now());
        }
        incidentRepository.save(incident);
        timeline.record(incident, IncidentEventType.MARKED_FALSE_REPORT, caller, Map.of("reason", type.name()));

        writeAudit(caller.getId(), "INCIDENT_MARKED_FALSE_REPORT", citizenIdOf(incident),
                "Incident #" + incidentId + " marked as " + type);

        IncidentResponse response = incidentMapper.toResponse(incident);
        incidentEventPublisher.notifyIncidentsChanged();
        if (statusBefore != IncidentStatus.CANCELLED && incident.getStatus() == IncidentStatus.CANCELLED) {
            notificationPublisher.incidentClosedAsFalseReport(incident);
        }
        return response;
    }

    @Override
    @Transactional
    public IncidentResponse clearFalseReport(Long callerId, Long incidentId) {
        User caller = requireAnyRole(callerId, ADMIN_ROLES, "Only an admin can clear a false-report mark");

        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        if (incident.getFalseReportType() == null) {
            throw new ConflictException("This incident is not marked as a false report");
        }

        FalseReportType previous = incident.getFalseReportType();
        incident.setFalseReportType(null);
        incident.setFalseReportMarkedAt(null);
        incident.setFalseReportMarkedBy(null);
        incidentRepository.save(incident);
        timeline.record(incident, IncidentEventType.FALSE_REPORT_CLEARED, caller);

        writeAudit(caller.getId(), "INCIDENT_FALSE_REPORT_CLEARED", citizenIdOf(incident),
                "Incident #" + incidentId + " no longer marked as " + previous);

        IncidentResponse response = incidentMapper.toResponse(incident);
        incidentEventPublisher.notifyIncidentsChanged();
        return response;
    }

    /** Whoever filed the report. For a phone report the caller has no account, so dispatch acts for them. */
    private boolean mayActAsReporter(Long userId, Incident incident) {
        if (incident.getSource() != IncidentSource.PHONE_CALL) {
            return incident.isReportedBy(userId);
        }
        return userRepository.findById(userId)
                .map(user -> user.getRole() != null && DISPATCH_ROLES.contains(user.getRole().getRoleName().toUpperCase()))
                .orElse(false);
    }

    private static Long citizenIdOf(Incident incident) {
        return incident.getCitizen() == null ? null : incident.getCitizen().getId();
    }

    private boolean hasUnitOnScene(Long incidentId) {
        return missionRepository.findByIncidentId(incidentId).stream()
                .anyMatch(m -> m.getStatus() == MissionStatus.ARRIVED || m.getStatus() == MissionStatus.COMPLETED);
    }

    private User requireAnyRole(Long userId, List<String> allowedRoles, String message) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean allowed = user.getRole() != null && allowedRoles.contains(user.getRole().getRoleName().toUpperCase());
        if (!allowed) {
            throw new IllegalArgumentException(message);
        }
        return user;
    }

    private void writeAudit(Long actorId, String action, Long targetUserId, String details) {
        AuditLog entry = new AuditLog();
        entry.setActorUserId(actorId);
        entry.setAction(action);
        entry.setTargetUserId(targetUserId);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }

    @Override
    @Transactional
    public IncidentResponse dismissDuplicateSuggestion(Long callerId, Long incidentId) {
        User caller = userRepository.findById(callerId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean isDispatcherOrAdmin = caller.getRole() != null
                && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN").contains(caller.getRole().getRoleName().toUpperCase());
        if (!isDispatcherOrAdmin) {
            throw new IllegalArgumentException("Only a dispatcher or admin can dismiss a duplicate suggestion");
        }

        Incident incident = incidentRepository.findById(incidentId).orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        incidentOwnership.requireOwner(incident, callerId);
        incident.setAiSuggestedDuplicateOf(null);
        incident.setAiDuplicateConfidence(null);
        incidentEventPublisher.notifyIncidentsChanged();
        return incidentMapper.toResponse(incidentRepository.save(incident));
    }

    @Override
    public void retryAiPriority(Long incidentId) {
        if (!incidentRepository.existsById(incidentId)) {
            throw new ResourceNotFoundException("Incident not found");
        }
        events.publishEvent(new IncidentAiEvents.TriageRetryRequested(incidentId));   // first: it takes the queue slot
        events.publishEvent(new IncidentAiEvents.EvidenceChanged(incidentId));
    }

    @Override
    @Transactional
    public void deleteIncident(Long incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        for (Mission mission : missionRepository.findByIncidentId(incidentId)) {
            ResponseUnit unit = mission.getUnit();
            // An ended mission no longer holds its unit, which may be busy with another incident by now.
            if (!IncidentLifecycle.ENDED.contains(mission.getStatus()) && unit.getStatus() == UnitStatus.BUSY) {
                unit.setStatus(UnitStatus.AVAILABLE);
                responseUnitRepository.save(unit);
            }
            missionRepository.delete(mission);
        }

        chatMessageRepository.deleteByIncidentId(incidentId);

        incidentRepository.delete(incident);
        missionEventPublisher.notifyMissionChanged(incidentId);

        // Remove the incident's evidence files from Supabase Storage -- but
        // only once the DB delete has actually committed, so a rollback
        // never leaves rows pointing at files we already destroyed. A
        // storage failure is logged, not thrown: the incident is already
        // gone and the admin shouldn't see an error for orphaned files.
        final String storageFolder = "incidents/" + incidentId;
        Runnable cleanup = () -> {
            try {
                supabaseStorageService.deleteFolder(storageFolder);
            } catch (Exception e) {
                log.error("Incident {} deleted, but cleaning up storage folder {} failed", incidentId, storageFolder, e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanup.run();
                }
            });
        } else {
            cleanup.run();
        }
    }

    private void requireCanView(Long callerId, Incident incident) {
        User caller = userRepository.findById(callerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isDispatcherOrAdmin = caller.getRole() != null && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN")
                .contains(caller.getRole().getRoleName().toUpperCase());

        if (isDispatcherOrAdmin || incident.isReportedBy(callerId)) {
            return;
        }

        // Viewing history is different from acting on an incident -- a crew whose unit was offered it and did not
        // turn it down (including a long-completed mission) can still look back at it, not just currently-active
        // ones. A rejected or withdrawn offer gives no access.
        if (!missionParticipantRepository.hasAccessToIncident(callerId, incident.getId())) {
            throw new IllegalArgumentException("You do not have access to this incident");
        }
    }
}
