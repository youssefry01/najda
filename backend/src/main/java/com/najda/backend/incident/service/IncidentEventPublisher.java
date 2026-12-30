package com.najda.backend.incident.service;

import com.najda.backend.config.AfterCommit;
import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Live nudge: some incident was created or changed. Carries no data; clients refetch over REST. */
@Service
public class IncidentEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public IncidentEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void notifyIncidentsChanged() {
        AfterCommit.run(() -> messagingTemplate.convertAndSend("/topic/incidents", (Object) Map.of("type", "refresh")));
    }
}
