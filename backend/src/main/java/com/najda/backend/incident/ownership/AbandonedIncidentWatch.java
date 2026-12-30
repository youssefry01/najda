package com.najda.backend.incident.ownership;

import com.najda.backend.incident.repository.IncidentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Gives incidents back to the queue when the dispatcher handling them is no longer there. */
@Component
public class AbandonedIncidentWatch {

    private static final Logger log = LoggerFactory.getLogger(AbandonedIncidentWatch.class);

    private final IncidentRepository incidentRepository;
    private final DispatcherPresence presence;
    private final IncidentOwnership ownership;

    public AbandonedIncidentWatch(IncidentRepository incidentRepository, DispatcherPresence presence,
                                  IncidentOwnership ownership) {
        this.incidentRepository = incidentRepository;
        this.presence = presence;
        this.ownership = ownership;
    }

    @Scheduled(fixedDelay = 15_000)
    public void releaseAbandoned() {
        for (IncidentRepository.OwnedIncident owned : incidentRepository.findOpenOwned()) {
            if (presence.isOnline(owned.getOwnerId())) {
                continue;
            }
            try {
                ownership.releaseAbandoned(owned.getIncidentId());
            } catch (RuntimeException e) {
                log.warn("Could not release abandoned incident {}: {}", owned.getIncidentId(), e.getMessage());
            }
        }
    }
}
