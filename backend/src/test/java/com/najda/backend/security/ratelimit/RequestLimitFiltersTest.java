package com.najda.backend.security.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.support.MovableClock;
import com.najda.backend.support.TestUsers;
import com.najda.backend.user.model.User;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

class RequestLimitFiltersTest {

    private final MovableClock clock = new MovableClock();
    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(clock);
    private final ProtectionProperties limits = ClientAddressTest.limits("", 5, 3);
    private final FloodFilter flood = new FloodFilter(limiter, new ClientAddress(limits, true), limits);
    private final UserChangeLimitFilter changes = new UserChangeLimitFilter(limiter, limits);

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aFloodFromOneAddressIsTurnedAwayWhileEveryoneElseContinues() throws Exception {
        for (int i = 0; i < 5; i++) assertEquals(200, send(flood, "GET", "1.1.1.1").getStatus());

        MockHttpServletResponse refused = send(flood, "GET", "1.1.1.1");
        assertEquals(429, refused.getStatus());
        assertNotNull(refused.getHeader("Retry-After"));
        assertTrue(refused.getContentAsString().contains("\"status\":429"));
        assertEquals(200, send(flood, "GET", "2.2.2.2").getStatus());

        clock.advance(Duration.ofMinutes(1));
        assertEquals(200, send(flood, "GET", "1.1.1.1").getStatus());
    }

    @Test
    void anAccountCannotChangeThingsEndlesslyByMovingBetweenAddresses() throws Exception {
        signIn(TestUsers.user(1, "CITIZEN"));
        for (int i = 0; i < 3; i++) assertEquals(200, send(changes, "POST", "1.1.1." + i).getStatus());
        assertEquals(429, send(changes, "POST", "9.9.9.9").getStatus());
        assertEquals(200, send(changes, "GET", "9.9.9.9").getStatus());

        signIn(TestUsers.user(2, "CITIZEN"));
        assertEquals(200, send(changes, "POST", "9.9.9.9").getStatus());
    }

    private static void signIn(User user) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private static MockHttpServletResponse send(OncePerRequestFilter filter, String method, String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/incidents");
        request.addHeader("CF-Connecting-IP", address);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
