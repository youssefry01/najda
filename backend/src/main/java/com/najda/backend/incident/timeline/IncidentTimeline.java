package com.najda.backend.incident.timeline;

import com.najda.backend.incident.model.Incident;
import com.najda.backend.user.model.User;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records who did what to an incident, in the same transaction as the change itself: one cannot exist without the other. */
@Component
public class IncidentTimeline {

    /** An entry as the console shows it. {@code actor} is null when the system did it. */
    public record Entry(Long id, IncidentEventType type, String actor, Map<String, String> details, java.time.Instant at) {}

    private final IncidentEventRepository repository;
    private final Clock clock;

    public IncidentTimeline(IncidentEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Incident incident, IncidentEventType type, User actor) {
        record(incident, type, actor, Map.of());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Incident incident, IncidentEventType type, User actor, Map<String, String> details) {
        repository.save(new IncidentEvent(incident, type, actor, details, clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<Entry> read(Long incidentId) {
        return repository.findTimeline(incidentId).stream()
                .map(event -> new Entry(event.getId(), event.getType(),
                        event.getActor() == null ? null : event.getActor().getFullName(),
                        event.getDetails(), event.getCreatedAt()))
                .toList();
    }
}
