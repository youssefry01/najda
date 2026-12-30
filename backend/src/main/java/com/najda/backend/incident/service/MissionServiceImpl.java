package com.najda.backend.incident.service;

import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.ResourceNotFoundException;
import com.najda.backend.incident.dto.MissionResponse;
import com.najda.backend.incident.dto.IncidentResponderResponse;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.user.model.User;
import com.najda.backend.incident.model.MissionParticipant;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.ownership.IncidentOwnership;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionParticipantRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.unit.model.RoleInShift;
import com.najda.backend.unit.model.ShiftAssignment;
import com.najda.backend.facility.model.Facility;
import com.najda.backend.unit.model.ResponseUnit;
import com.najda.backend.unit.model.UnitStatus;
import com.najda.backend.unit.model.UnitType;
import com.najda.backend.unit.repository.ShiftAssignmentRepository;
import com.najda.backend.unit.repository.ResponseUnitRepository;
import com.najda.backend.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Set;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class MissionServiceImpl implements MissionService {

    private final MissionRepository missionRepository;
    private final MissionParticipantRepository missionParticipantRepository;
    private final IncidentRepository incidentRepository;
    private final ResponseUnitRepository responseUnitRepository;
    private final ShiftAssignmentRepository shiftAssignmentRepository;
    private final UserRepository userRepository;
    private final MissionEventPublisher missionEventPublisher;

    private static final Set<IncidentStatus> TERMINAL_STATUSES = EnumSet.of(IncidentStatus.RESOLVED, IncidentStatus.CANCELLED);
    private static final Set<IncidentStatus> OPEN_STATUSES =
            EnumSet.of(IncidentStatus.NEW, IncidentStatus.AI_PROCESSED, IncidentStatus.DISPATCHER_REVIEW);

    private static final Set<MissionStatus> STAND_DOWN_STATUSES =
        EnumSet.of(MissionStatus.OFFERED, MissionStatus.ACCEPTED, MissionStatus.EN_ROUTE);

    /** Unit types whose live position is never shared through the citizen-safe view.
    Police patrols are tactical; add FIRST_RESPONDER here if you'd rather not expose
    volunteers' personal locations either. */
    private static final Set<UnitType> POSITION_HIDDEN_TYPES = EnumSet.of(UnitType.POLICE_CAR);

    private final NotificationPublisher notificationPublisher;
    private final MissionCrewSync missionCrewSync;
    private final IncidentLifecycle incidentLifecycle;
    private final IncidentOwnership incidentOwnership;
    private final IncidentTimeline timeline;

    public MissionServiceImpl(
            MissionRepository missionRepository,
            MissionParticipantRepository missionParticipantRepository,
            IncidentRepository incidentRepository,
            ResponseUnitRepository responseUnitRepository,
            ShiftAssignmentRepository shiftAssignmentRepository,
            UserRepository userRepository,
            MissionEventPublisher missionEventPublisher,
            NotificationPublisher notificationPublisher,
            MissionCrewSync missionCrewSync,
            IncidentLifecycle incidentLifecycle,
            IncidentOwnership incidentOwnership,
            IncidentTimeline timeline) {
        this.missionRepository = missionRepository;
        this.missionParticipantRepository = missionParticipantRepository;
        this.incidentRepository = incidentRepository;
        this.responseUnitRepository = responseUnitRepository;
        this.shiftAssignmentRepository = shiftAssignmentRepository;
        this.userRepository = userRepository;
        this.missionEventPublisher = missionEventPublisher;
        this.notificationPublisher = notificationPublisher;
        this.missionCrewSync = missionCrewSync;
        this.incidentLifecycle = incidentLifecycle;
        this.incidentOwnership = incidentOwnership;
        this.timeline = timeline;
    }

    @Override
    @Transactional
    public MissionResponse assignUnitMission(Long dispatcherId, Long incidentId, Long unitId) {
        Incident incident = requireIncident(incidentId);

        if (TERMINAL_STATUSES.contains(incident.getStatus())) {
            throw new ConflictException("This incident is already " + incident.getStatus() + " -- units can no longer be assigned to it");
        }

        incidentOwnership.requireOwner(incident, dispatcherId);

        ResponseUnit unit = responseUnitRepository.findByIdForUpdate(unitId)
                .orElseThrow(() -> new ResourceNotFoundException("Unit not found"));

        if (unit.getArchivedAt() != null) {
            throw new ConflictException("This unit has been retired");
        }

        if (unit.getStatus() != UnitStatus.AVAILABLE) {
            throw new ConflictException("This unit is no longer available -- it may have just been assigned");
        }

        shiftAssignmentRepository
                .findByUnitIdAndEndTimeIsNullAndRoleInShift(unitId, RoleInShift.LEAD)
                .orElseThrow(() -> new ConflictException("This unit has no active LEAD"));

        // A responder can report an emergency too. The unit they crew must never be sent to their own report:
        // they are the one who needs help, not the one who can give it.
        boolean reporterIsOnThisUnit = shiftAssignmentRepository.findByUnitIdAndEndTimeIsNull(unitId).stream()
                .anyMatch(shift -> incident.isReportedBy(shift.getEmployee().getId()));
        if (reporterIsOnThisUnit) {
            throw new ConflictException(
                    "The person who reported this emergency is on this unit's crew -- assign a different unit");
        }

        Mission mission = new Mission();
        mission.setIncident(incident);
        mission.setUnit(unit);
        mission.setStatus(MissionStatus.OFFERED);
        mission.setOfferedAt(Instant.now());
        mission.setAssignedBy(userRepository.findById(dispatcherId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found")));
        missionRepository.save(mission);

        unit.setStatus(UnitStatus.BUSY);
        responseUnitRepository.save(unit);

        List<ShiftAssignment> activeShifts = shiftAssignmentRepository.findByUnitIdAndEndTimeIsNull(unitId);
        for (ShiftAssignment shift : activeShifts) {
            MissionParticipant participant = new MissionParticipant();
            participant.setMission(mission);
            participant.setUser(shift.getEmployee());
            missionParticipantRepository.save(participant);
        }

        if (OPEN_STATUSES.contains(incident.getStatus())) {
            incident.setStatus(IncidentStatus.ASSIGNED);
            incidentRepository.save(incident);
        }

        record(mission, IncidentEventType.UNIT_ASSIGNED, mission.getAssignedBy());
        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        notificationPublisher.missionOffered(mission);
        return response;
    }

    @Override
    public List<MissionResponse> getMissionsForIncident(Long callerId, Long incidentId) {
        Incident incident = requireIncident(incidentId);
        requireCanViewMissions(callerId, incident);
        return missionRepository.findByIncidentId(incidentId).stream().map(this::toResponse).toList();
    }

    @Override
    public List<IncidentResponderResponse> getRespondersForIncident(Long callerId, Long incidentId) {
        Incident incident = requireIncident(incidentId);
        requireCanViewMissions(callerId, incident);
        return missionRepository.findByIncidentId(incidentId).stream()
                .filter(m -> MissionStatus.FIELD_ACTIVE.contains(m.getStatus()))
                .map(this::toResponderResponse)
                .toList();
    }

    private IncidentResponderResponse toResponderResponse(Mission mission) {
        ResponseUnit unit = mission.getUnit();
        boolean positionShared = !POSITION_HIDDEN_TYPES.contains(unit.getUnitType());
        // A unit that has not reported a position yet is still at its station.
        Facility station = unit.getFacility();
        Double latitude = unit.getLatitude() == null && station != null ? station.getLatitude() : unit.getLatitude();
        Double longitude = unit.getLongitude() == null && station != null ? station.getLongitude() : unit.getLongitude();
        return new IncidentResponderResponse(
                mission.getId(),
                unit.getUnitType(),
                mission.getStatus(),
                positionShared ? latitude : null,
                positionShared ? longitude : null);
    }

    @SuppressWarnings("null")
    @Override
    public List<MissionResponse> getMyMissions(Long userId) {
        return missionParticipantRepository.findByUserId(userId).stream()
                .map(MissionParticipant::getMission)
                .distinct()
                .sorted(Comparator.comparing(Mission::getOfferedAt).reversed())
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public MissionResponse acceptMission(Long actorId, Long missionId) {
        Mission mission = requireMission(missionId);
        requireMissionStatus(mission, MissionStatus.OFFERED);
        requireIsLead(actorId, mission);

        mission.setStatus(MissionStatus.ACCEPTED);
        mission.setAcceptedAt(Instant.now());
        missionRepository.save(mission);
        // The crew can change between the offer and the acceptance: from here on the participants are the people
        // who actually took the mission, not whoever happened to be on the unit when it was offered.
        missionCrewSync.reconcileOnAccept(mission);
        record(mission, IncidentEventType.UNIT_ACCEPTED, actor(actorId));

        ResponseUnit unit = mission.getUnit();
        unit.setStatus(UnitStatus.BUSY);
        responseUnitRepository.save(unit);

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        notificationPublisher.missionAccepted(mission);
        return response;
    }

    @Override
    @Transactional
    public MissionResponse rejectMission(Long actorId, Long missionId, String reason) {
        Mission mission = requireMission(missionId);
        requireMissionStatus(mission, MissionStatus.OFFERED);
        requireIsLead(actorId, mission);

        mission.setStatus(MissionStatus.REJECTED);
        mission.setRejectionReason(reason);
        missionRepository.save(mission);

        ResponseUnit unit = mission.getUnit();
        unit.setStatus(UnitStatus.AVAILABLE);
        responseUnitRepository.save(unit);

        incidentLifecycle.afterMissionStoodDown(mission);
        record(mission, IncidentEventType.UNIT_REJECTED, actor(actorId));

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        notificationPublisher.missionRejected(mission, actorId);
        return response;
    }

    @Override
    @Transactional
    public MissionResponse withdrawMission(Long actorId, Long missionId) {
        Mission mission = requireMission(missionId);
        requireIsLead(actorId, mission);

        if (mission.getStatus() != MissionStatus.ACCEPTED && mission.getStatus() != MissionStatus.EN_ROUTE) {
            throw new ConflictException("Only an ACCEPTED or EN_ROUTE mission can be withdrawn -- once ARRIVED, ask a dispatcher to cancel it instead");
        }

        MissionResponse withdrawn = performCancel(mission);
        record(mission, IncidentEventType.UNIT_WITHDREW, actor(actorId));
        notificationPublisher.missionWithdrawn(mission, actorId);
        return withdrawn;
    }

    @Override
    @Transactional
    public MissionResponse cancelMission(Long callerId, Long missionId) {
        Mission mission = requireMission(missionId);
        User caller = userRepository.findById(callerId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean isDispatcherOrAdmin = caller.getRole() != null
                && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN").contains(caller.getRole().getRoleName().toUpperCase());
        if (!isDispatcherOrAdmin) {
            throw new IllegalArgumentException("Only a dispatcher or admin can cancel a unit assignment");
        }
        if (IncidentLifecycle.ENDED.contains(mission.getStatus())) {
            throw new ConflictException("This mission is already " + mission.getStatus());
        }

        incidentOwnership.requireOwner(mission.getIncident(), callerId);

        MissionResponse cancelled = performCancel(mission);
        record(mission, IncidentEventType.ASSIGNMENT_CANCELLED, caller);
        notificationPublisher.missionCancelled(mission);
        return cancelled;
    }

    @Override
    @Transactional
    public void cancelOpenMissionsForIncident(Long incidentId) {
        missionRepository.findByIncidentId(incidentId).stream()
                .filter(mission -> STAND_DOWN_STATUSES.contains(mission.getStatus()))
                .forEach(this::cancelAndNotify);
    }

    /** Shared by both cancelMission (dispatcher/admin, any non-terminal
        status) and withdrawMission (LEAD self-service, ACCEPTED/EN_ROUTE
        only) -- the state transition is identical, only who's allowed to
        trigger it and from which statuses differs. */
    /** Stands a mission down on dispatch's / the citizen's behalf and tells its crew. */
    private void cancelAndNotify(Mission mission) {
        performCancel(mission);
        notificationPublisher.missionCancelled(mission);
    }

    private MissionResponse performCancel(Mission mission) {
        mission.setStatus(MissionStatus.CANCELLED);
        missionRepository.save(mission);

        ResponseUnit unit = mission.getUnit();
        unit.setStatus(UnitStatus.AVAILABLE);
        responseUnitRepository.save(unit);

        incidentLifecycle.afterMissionStoodDown(mission);

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        return response;
    }

    @Override
    @Transactional
    public MissionResponse markEnRoute(Long actorId, Long missionId) {
        Mission mission = requireMission(missionId);
        requireMissionStatus(mission, MissionStatus.ACCEPTED);
        requireIsLead(actorId, mission);

        mission.setStatus(MissionStatus.EN_ROUTE);
        missionRepository.save(mission);
        record(mission, IncidentEventType.UNIT_EN_ROUTE, actor(actorId));

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        notificationPublisher.missionEnRoute(mission);
        return response;
    }

    @Override
    @Transactional
    public MissionResponse markArrived(Long actorId, Long missionId) {
        Mission mission = requireMission(missionId);
        requireMissionStatus(mission, MissionStatus.EN_ROUTE);
        requireIsLead(actorId, mission);

        mission.setStatus(MissionStatus.ARRIVED);
        mission.setArrivedAt(Instant.now());
        missionRepository.save(mission);
        record(mission, IncidentEventType.UNIT_ARRIVED, actor(actorId));

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        notificationPublisher.missionArrived(mission);
        return response;
    }

    @Override
    @Transactional
    public MissionResponse completeMission(Long actorId, Long missionId) {
        Mission mission = requireMission(missionId);
        requireMissionStatus(mission, MissionStatus.ARRIVED);
        requireIsLead(actorId, mission);

        if (mission.getUnit().getUnitType() == UnitType.AMBULANCE) {
            throw new ConflictException(
                    "AMBULANCE missions complete via hospital arrival, not this endpoint -- see HospitalTransferService");
        }

        mission.setStatus(MissionStatus.COMPLETED);
        mission.setCompletedAt(Instant.now());
        missionRepository.save(mission);

        ResponseUnit unit = mission.getUnit();
        unit.setStatus(UnitStatus.AVAILABLE);
        responseUnitRepository.save(unit);

        record(mission, IncidentEventType.UNIT_FINISHED, actor(actorId));
        incidentLifecycle.afterMissionCompleted(mission);

        MissionResponse response = toResponse(mission);
        missionEventPublisher.notifyMissionChanged(response.incidentId());
        return response;
    }

    // ---------- shared helpers ----------

    private void record(Mission mission, IncidentEventType type, User actor) {
        ResponseUnit unit = mission.getUnit();
        String name = unit.getPlateNumber() != null ? unit.getPlateNumber()
                : unit.getOwner() != null ? unit.getOwner().getFullName() : "#" + unit.getId();
        timeline.record(mission.getIncident(), type, actor,
                Map.of("unit", name, "unitType", unit.getUnitType().name()));
    }

    private User actor(Long userId) {
        return userRepository.getReferenceById(userId);
    }

    private void requireIsLead(Long actorId, Mission mission) {
        ShiftAssignment leadShift = shiftAssignmentRepository
                .findByUnitIdAndEndTimeIsNullAndRoleInShift(mission.getUnit().getId(), RoleInShift.LEAD)
                .orElseThrow(() -> new ConflictException("This unit has no active LEAD"));

        if (!leadShift.getEmployee().getId().equals(actorId)) {
            throw new IllegalArgumentException("Only this unit's LEAD can act on this mission");
        }
    }

    private void requireCanViewMissions(Long callerId, Incident incident) {
        User caller = userRepository.findById(callerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isDispatcherOrAdmin = caller.getRole() != null && List.of("DISPATCHER", "ADMIN", "SUPER_ADMIN")
                .contains(caller.getRole().getRoleName().toUpperCase());
        if (isDispatcherOrAdmin || incident.isReportedBy(callerId)) {
            return;
        }

        if (!missionParticipantRepository.hasAccessToIncident(callerId, incident.getId())) {
            throw new IllegalArgumentException("You do not have access to this incident's missions");
        }
    }

    private void requireMissionStatus(Mission mission, MissionStatus expected) {
        if (mission.getStatus() != expected) {
            throw new ConflictException(
                    "Expected mission status " + expected + " but it is " + mission.getStatus());
        }
    }

    private Incident requireIncident(Long id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
    }

    private Mission requireMission(Long id) {
        return missionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mission not found"));
    }

    private MissionResponse toResponse(Mission mission) {
        List<String> participantNames = missionParticipantRepository.findByMissionId(mission.getId())
                .stream()
                .map(p -> p.getUser().getFirstName() + " " + p.getUser().getLastName())
                .toList();

        return new MissionResponse(
                mission.getId(),
                mission.getIncident().getId(),
                mission.getUnit().getUnitType(),
                mission.getUnit().getId(),
                mission.getUnit().getPlateNumber(),
                mission.getStatus(),
                participantNames,
                mission.getOfferedAt(),
                mission.getAcceptedAt(),
                mission.getArrivedAt(),
                mission.getCompletedAt(),
                mission.getIncident().getCancellationCategory(),
                mission.getAssignedBy() == null ? null
                        : mission.getAssignedBy().getFirstName() + " " + mission.getAssignedBy().getLastName()
        );
    }
}