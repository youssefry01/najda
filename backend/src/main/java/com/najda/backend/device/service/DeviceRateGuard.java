package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceApiException;
import com.najda.backend.exceptions.TooManyRequestsException;
import com.najda.backend.security.ratelimit.InMemoryRateLimiter;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Per-device rate limits, answered in the device error format (429 RATE_LIMITED with Retry-After). */
@Component
public class DeviceRateGuard {

    private final InMemoryRateLimiter limiter;

    public DeviceRateGuard(InMemoryRateLimiter limiter) {
        this.limiter = limiter;
    }

    public void check(String bucket, Long deviceId, int maxPerMinute) {
        try {
            limiter.check("device-" + bucket + ":" + deviceId, maxPerMinute, Duration.ofMinutes(1));
        } catch (TooManyRequestsException e) {
            throw new DeviceApiException(429, "RATE_LIMITED", "Too many requests. Slow down and retry.", e.getRetryAfter());
        }
    }
}