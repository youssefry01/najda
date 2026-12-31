package com.najda.backend.incident.service;

import com.najda.backend.config.AfterCommit;
import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Live nudge: an incident's chat has a new message. The text is never sent over the socket, only read over REST. */
@Service
public class ChatEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public ChatEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void notifyChatChanged(Long incidentId) {
        AfterCommit.run(() -> messagingTemplate.convertAndSend(
                "/topic/incidents/" + incidentId + "/chat", (Object) Map.of("type", "refresh")));
    }
}
