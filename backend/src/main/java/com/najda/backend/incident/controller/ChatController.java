package com.najda.backend.incident.controller;

import com.najda.backend.incident.dto.SendChatMessageRequest;
import com.najda.backend.incident.service.ChatService;
import com.najda.backend.user.model.User;
import com.najda.backend.security.ratelimit.InMemoryRateLimiter;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/incidents/{incidentId}/chat")
public class ChatController {

    private static final int MAX_MESSAGES_PER_MINUTE = 40;

    private final ChatService chatService;
    private final InMemoryRateLimiter rateLimiter;

    public ChatController(ChatService chatService, InMemoryRateLimiter rateLimiter) {
        this.chatService = chatService;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping
    public ResponseEntity<?> getMessages(@AuthenticationPrincipal User user, @PathVariable Long incidentId) {
        try {
            return ResponseEntity.ok(chatService.getMessages(user.getId(), incidentId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<?> sendMessage(
            @AuthenticationPrincipal User user,
            @PathVariable Long incidentId,
            @Valid @RequestBody SendChatMessageRequest request) {
        rateLimiter.check("chat:user:" + user.getId(), MAX_MESSAGES_PER_MINUTE, Duration.ofMinutes(1));
        try {
            return ResponseEntity.ok(chatService.sendMessage(user.getId(), incidentId, request.content()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(403).body(Map.of("error", e.getMessage()));
        }
    }
}