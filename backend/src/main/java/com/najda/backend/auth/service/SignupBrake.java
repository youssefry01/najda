package com.najda.backend.auth.service;

import com.najda.backend.exceptions.TooManyRequestsException;
import com.najda.backend.security.ratelimit.InMemoryRateLimiter;
import com.najda.backend.security.ratelimit.ProtectionProperties;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The last line against mass sign-ups that come from many addresses at once. It counts only what is about to happen for
 * real, an email sent or an account created, so failed attempts cannot use it up. People with an account are unaffected.
 */
@Component
@RequiredArgsConstructor
public class SignupBrake {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final InMemoryRateLimiter limiter;
    private final ProtectionProperties properties;

    void beforeSendingCode() {
        check("signup-codes:all", properties.signupCodesPerHour());
    }

    void beforeCreatingAccount() {
        check("signups:all", properties.newAccountsPerHour());
    }

    private void check(String key, int max) {
        try {
            limiter.check(key, max, WINDOW);
        } catch (TooManyRequestsException e) {
            throw new TooManyRequestsException(
                    "Too many people are signing up right now. Please try again later. "
                            + "If this is an emergency, call 122 (police), 123 (ambulance) or 180 (fire).",
                    e.getRetryAfter());
        }
    }
}
