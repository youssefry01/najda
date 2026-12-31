package com.najda.backend.incident.service;

import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What happens to an incident when one of its missions ends. The only place these rules live, so a police, fire or
 * ambulance mission always has the same effect. Every method runs inside the caller's transaction.
 */
@Component
public class IncidentLifecycle {

    /** Statuses a mission never leaves. */
    public static final Set<MissionStatus> ENDED =
            EnumSet.of(MissionStatus.COMPLETED, MissionStatus.CANCELLED, MissionStatus.REJECTED);

    private final MissionRepository missionRepository;
    private final IncidentRepository incidentRepository;
    private final NotificationPublisher notificationPublisher;
    private final IncidentTimeline timeline;

    public IncidentLifecycle(MissionRepository missionRepository, IncidentRepository incidentRepository,
                             NotificationPublisher notificationPublisher, IncidentTimeline timeline) {
        this.missionRepository = missionRepository;
        this.incidentRepository = incidentRepository;
        this.notificationPublisher = notificationPublisher;
        this.timeline = timeline;
    }

    /** A unit finished its work: the incident is resolved once nobody is still working on it. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void afterMissionCompleted(Mission mission) {
        Incident incident = mission.getIncident();
        if (someoneElseIsWorkingOn(incident, mission)) {
            return;
        }
        incident.setStatus(IncidentStatus.RESOLVED);
        incidentRepository.save(incident);
        timeline.record(incident, IncidentEventType.RESOLVED, null);
        notificationPublisher.incidentResolved(incident);
    }

    /** A unit refused, withdrew or was stood down: with nobody left, the incident goes back to the dispatch queue. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void afterMissionStoodDown(Mission mission) {
        Incident incident = mission.getIncident();
        if (incident.getStatus() != IncidentStatus.ASSIGNED || someoneElseIsWorkingOn(incident, mission)) {
            return;
        }
        incident.setStatus(IncidentStatus.DISPATCHER_REVIEW);
        incidentRepository.save(incident);
    }

    private boolean someoneElseIsWorkingOn(Incident incident, Mission ended) {
        return missionRepository.findByIncidentId(incident.getId()).stream()
                .anyMatch(other -> !other.getId().equals(ended.getId()) && !ENDED.contains(other.getStatus()));
    }
}
