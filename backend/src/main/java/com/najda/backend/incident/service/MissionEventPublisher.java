package com.najda.backend.incident.service;

import com.najda.backend.config.AfterCommit;
import java.util.List;
import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Live nudges about missions. Payload-free, like every topic: clients refetch over REST, where access is checked. */
@Service
public class MissionEventPublisher {

    private static final Object REFRESH = Map.of("type", "refresh");

    private final SimpMessagingTemplate messagingTemplate;

    public MissionEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** A mission changed. That also changes its unit's availability and often the incident's status, so screens
        showing any of the three hear about it -- in particular every other dispatcher's queue and unit list. */
    public void notifyMissionChanged(Long incidentId) {
        AfterCommit.run(() -> List.of("/topic/missions", "/topic/units", "/topic/incidents")
                .forEach(topic -> messagingTemplate.convertAndSend(topic, REFRESH)));
        notifyRespondersChanged(incidentId);
    }

    /** Only the units working this incident changed: lets a citizen's map refetch for its own incident alone. */
    public void notifyRespondersChanged(Long incidentId) {
        AfterCommit.run(() -> messagingTemplate.convertAndSend("/topic/incidents/" + incidentId + "/responders", REFRESH));
    }
}
