package com.najda.backend.security.websocket;

import com.najda.backend.security.token.InvalidTokenException;
import com.najda.backend.security.token.TokenVerifier;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.security.Principal;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Guards the live-update socket. The HTTP handshake cannot carry an Authorization header from a browser, so the ID
 * token travels in the STOMP CONNECT frame instead:
 * <ul>
 *   <li>CONNECT needs a valid token of an enabled account;</li>
 *   <li>SUBSCRIBE is checked against {@link LiveTopicPolicy};</li>
 *   <li>SEND is always refused: clients only listen. The simple broker would otherwise relay whatever a client
 *       publishes to everyone subscribed, e.g. a forged chat message.</li>
 * </ul>
 */
@Component
public class StompAccessInterceptor implements ChannelInterceptor {

    private static final String BEARER = "Bearer ";

    private final TokenVerifier tokenVerifier;
    private final UserRepository userRepository;
    private final LiveTopicPolicy topicPolicy;

    /**
     * @param userRepository lazy, because the database layer collects every task executor while it starts, including the
     *                       WebSocket ones, and those need this interceptor
     */
    public StompAccessInterceptor(TokenVerifier tokenVerifier, @Lazy UserRepository userRepository, LiveTopicPolicy topicPolicy) {
        this.tokenVerifier = tokenVerifier;
        this.userRepository = userRepository;
        this.topicPolicy = topicPolicy;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (frame == null || frame.getCommand() == null) {
            return message;   // heartbeats
        }
        StompCommand command = frame.getCommand();
        switch (command) {
            case CONNECT, STOMP -> frame.setUser(signIn(frame));
            case SUBSCRIBE -> requireMaySubscribe(frame);
            case SEND -> throw new AccessDeniedException("Clients cannot publish to live topics");
            default -> { /* UNSUBSCRIBE, DISCONNECT, ACK...: nothing to protect */ }
        }
        return message;
    }

    private Principal signIn(StompHeaderAccessor frame) {
        String header = frame.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith(BEARER)) {
            throw new AccessDeniedException("Sign in to receive live updates");
        }
        try {
            String uid = tokenVerifier.verify(header.substring(BEARER.length())).uid();
            User user = userRepository.findByFirebaseUidWithAssociations(uid)
                    .filter(User::isEnabled)
                    .orElseThrow(() -> new AccessDeniedException("No active account for this sign-in"));
            return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        } catch (InvalidTokenException e) {
            throw new AccessDeniedException("The sign-in has expired", e);
        }
    }

    private void requireMaySubscribe(StompHeaderAccessor frame) {
        boolean allowed = frame.getUser() instanceof UsernamePasswordAuthenticationToken signedIn
                && signedIn.getPrincipal() instanceof User user
                && topicPolicy.maySubscribe(user, frame.getDestination());
        if (!allowed) {
            throw new AccessDeniedException("Not allowed to listen to " + frame.getDestination());
        }
    }
}
