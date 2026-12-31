package com.najda.backend.security.websocket;

import com.najda.backend.user.model.User;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Who may listen to which live topic. Topics only ever carry "something changed" nudges, never data; the data is then
 * read over REST, where every permission is checked. This policy limits who learns even that much.
 *
 * Anything not listed is refused, which also rejects wildcard subscriptions such as {@code /topic/**}.
 */
@Component
public class LiveTopicPolicy {

    private static final Set<String> DISPATCH = Set.of("DISPATCHER", "ADMIN", "SUPER_ADMIN");
    private static final Set<String> ADMIN = Set.of("ADMIN", "SUPER_ADMIN");

    private static final Pattern OWN_NOTIFICATIONS = Pattern.compile("/topic/users/(\\d+)/notifications");
    private static final Pattern PRESENCE = Pattern.compile("/topic/incidents/\\d+/presence");
    private static final List<Pattern> ANY_SIGNED_IN_USER = List.of(
            Pattern.compile("/topic/(incidents|missions|units|facilities|vitals|hospital-transfers)"),
            Pattern.compile("/topic/incidents/\\d+/(chat|responders)"),
            Pattern.compile("/topic/hospital-transfers/\\d+/vitals"));

    public boolean maySubscribe(User user, String destination) {
        if (destination == null) {
            return false;
        }
        Matcher own = OWN_NOTIFICATIONS.matcher(destination);
        if (own.matches()) {
            return own.group(1).equals(String.valueOf(user.getId()));
        }
        if (destination.equals("/topic/users")) {
            return hasRole(user, ADMIN);
        }
        if (PRESENCE.matcher(destination).matches()) {
            return hasRole(user, DISPATCH);
        }
        return ANY_SIGNED_IN_USER.stream().anyMatch(topic -> topic.matcher(destination).matches());
    }

    private static boolean hasRole(User user, Set<String> allowed) {
        return user.getRole() != null && allowed.contains(user.getRole().getRoleName().toUpperCase());
    }
}
