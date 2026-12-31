package com.najda.backend.security.ratelimit;

import com.najda.backend.exceptions.TooManyRequestsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Turns a flood from one address away before it costs a token check or a database query. */
@Component
public class FloodFilter extends OncePerRequestFilter {

    private final InMemoryRateLimiter limiter;
    private final ClientAddress clientAddress;
    private final int maxPerMinute;

    public FloodFilter(InMemoryRateLimiter limiter, ClientAddress clientAddress, ProtectionProperties properties) {
        this.limiter = limiter;
        this.clientAddress = clientAddress;
        this.maxPerMinute = properties.requestsPerMinutePerAddress();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            limiter.check("requests:ip:" + clientAddress.of(request), maxPerMinute, Duration.ofMinutes(1));
        } catch (TooManyRequestsException refusal) {
            TooManyRequestsResponse.write(response, refusal);
            return;
        }
        chain.doFilter(request, response);
    }
}
