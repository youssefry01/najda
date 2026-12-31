package com.najda.backend.security.ratelimit;

import com.najda.backend.exceptions.TooManyRequestsException;
import com.najda.backend.user.model.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Caps how fast one account can change things, whatever address it uses. No person comes near the limit. */
@Component
public class UserChangeLimitFilter extends OncePerRequestFilter {

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");

    private final InMemoryRateLimiter limiter;
    private final int maxPerMinute;

    public UserChangeLimitFilter(InMemoryRateLimiter limiter, ProtectionProperties properties) {
        this.limiter = limiter;
        this.maxPerMinute = properties.changesPerMinutePerUser();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!READS.contains(request.getMethod()) && authentication != null && authentication.getPrincipal() instanceof User user) {
            try {
                limiter.check("changes:user:" + user.getId(), maxPerMinute, Duration.ofMinutes(1));
            } catch (TooManyRequestsException refusal) {
                TooManyRequestsResponse.write(response, refusal);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
