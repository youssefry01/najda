package com.najda.backend.incident.ownership;

import com.najda.backend.user.model.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Which dispatchers have their console open. Each console reports every {@code 20 s}.
 *
 * In memory and per instance, like the rate limiter: move it to a shared store if the backend is ever scaled out.
 */
@Component
public class DispatcherPresence {

    /** Three missed reports and a margin: long enough for a page reload or a short network drop. */
    static final Duration OFFLINE_AFTER = Duration.ofSeconds(75);

    public record OnlineDispatcher(Long id, String name) {}

    private record Seen(String name, Instant at) {}

    private final Map<Long, Seen> lastSeen = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Instant startedAt;

    public DispatcherPresence(Clock clock) {
        this.clock = clock;
        this.startedAt = clock.instant();
    }

    public void seen(User dispatcher) {
        lastSeen.put(dispatcher.getId(), new Seen(dispatcher.getFullName(), clock.instant()));
    }

    public void left(Long dispatcherId) {
        lastSeen.remove(dispatcherId);
    }

    public boolean isOnline(Long dispatcherId) {
        Instant now = clock.instant();
        // After a restart nobody has reported yet: give every console time to do so before calling anyone absent.
        if (now.isBefore(startedAt.plus(OFFLINE_AFTER))) {
            return true;
        }
        Seen seen = lastSeen.get(dispatcherId);
        return seen != null && seen.at().isAfter(now.minus(OFFLINE_AFTER));
    }

    public List<OnlineDispatcher> online() {
        Instant cutoff = clock.instant().minus(OFFLINE_AFTER);
        lastSeen.values().removeIf(seen -> !seen.at().isAfter(cutoff));
        return lastSeen.entrySet().stream()
                .map(entry -> new OnlineDispatcher(entry.getKey(), entry.getValue().name()))
                .sorted(Comparator.comparing(OnlineDispatcher::name))
                .toList();
    }
}
