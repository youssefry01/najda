package com.najda.backend.incident.ownership;

import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.ResourceNotFoundException;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.service.IncidentEventPublisher;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.time.Clock;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * One dispatcher handles an incident at a time; everyone else can watch. That is what lets a whole room of dispatchers
 * share one queue without sending two answers to the same emergency.
 *
 * Taking an incident locks its row, so of two dispatchers pressing "Take" together exactly one gets it. Acting on an
 * incident nobody owns takes it. Acting on someone else's is refused by name until it is taken over, on the record.
 */
@Service
public class IncidentOwnership {

    private static final Set<IncidentStatus> CLOSED = EnumSet.of(IncidentStatus.RESOLVED, IncidentStatus.CANCELLED);

    private final IncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final IncidentTimeline timeline;
    private final IncidentEventPublisher liveUpdates;
    private final NotificationPublisher notifications;
    private final DispatcherPresence presence;
    private final Clock clock;

    public IncidentOwnership(IncidentRepository incidentRepository, UserRepository userRepository,
                             IncidentTimeline timeline, IncidentEventPublisher liveUpdates,
                             NotificationPublisher notifications, DispatcherPresence presence, Clock clock) {
        this.incidentRepository = incidentRepository;
        this.userRepository = userRepository;
        this.timeline = timeline;
        this.liveUpdates = liveUpdates;
        this.notifications = notifications;
        this.presence = presence;
        this.clock = clock;
    }

    @Transactional
    public void take(Long incidentId, User dispatcher) {
        requireOwner(lockOpen(incidentId), dispatcher.getId());
    }

    /** Takes an incident away from the dispatcher handling it, who is told by whom and why. */
    @Transactional
    public void takeOver(Long incidentId, User dispatcher, String reason) {
        Incident incident = lockOpen(incidentId);
        User previous = incident.getOwner();
        if (previous == null || previous.getId().equals(dispatcher.getId())) {
            requireOwner(incident, dispatcher.getId());
            return;
        }
        setOwner(incident, dispatcher);
        timeline.record(incident, IncidentEventType.TAKEN_OVER, dispatcher,
                Map.of("from", previous.getFullName(), "reason", reason.strip()));
        notifications.incidentTakenOver(incident, previous, dispatcher);
    }

    @Transactional
    public void release(Long incidentId, User dispatcher) {
        Incident incident = lockOpen(incidentId);
        if (!incident.isOwnedBy(dispatcher.getId())) {
            throw new ConflictException("You are not handling this incident");
        }
        clearOwner(incident);
        timeline.record(incident, IncidentEventType.RELEASED, dispatcher);
    }

    /** The owner's console has gone silent: back to the queue, loudly, so nobody assumes it is being handled. */
    @Transactional
    public void releaseAbandoned(Long incidentId) {
        Incident incident = lockOpen(incidentId);
        User owner = incident.getOwner();
        if (owner == null || presence.isOnline(owner.getId())) {
            return;   // taken over, released or back online since it was looked at
        }
        clearOwner(incident);
        timeline.record(incident, IncidentEventType.OWNER_LOST, null, Map.of("from", owner.getFullName()));
        notifications.incidentUnattended(incident, owner);
    }

    /**
     * Every dispatcher action on an open incident goes through here, inside its own transaction.
     *
     * @throws ConflictException naming the dispatcher who is already handling it
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireOwner(Incident incident, Long dispatcherId) {
        if (CLOSED.contains(incident.getStatus()) || incident.isOwnedBy(dispatcherId)) {
            return;
        }
        if (incident.getOwner() != null) {
            throw new ConflictException(incident.getOwner().getFullName()
                    + " is handling this incident. Take it over first if you need to act on it.");
        }
        User dispatcher = userRepository.findById(dispatcherId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        setOwner(incident, dispatcher);
        timeline.record(incident, IncidentEventType.TAKEN, dispatcher);
    }

    private Incident lockOpen(Long incidentId) {
        Incident incident = incidentRepository.findByIdForUpdate(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        if (CLOSED.contains(incident.getStatus())) {
            throw new ConflictException("This incident is already closed");
        }
        return incident;
    }

    private void setOwner(Incident incident, User dispatcher) {
        presence.seen(dispatcher);   // acting is proof of being there, even before the first heartbeat
        incident.setOwner(dispatcher);
        incident.setOwnedSince(clock.instant());
        incidentRepository.save(incident);
        liveUpdates.notifyIncidentsChanged();
    }

    private void clearOwner(Incident incident) {
        incident.setOwner(null);
        incident.setOwnedSince(null);
        incidentRepository.save(incident);
        liveUpdates.notifyIncidentsChanged();
    }
}
