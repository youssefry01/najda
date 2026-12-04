package com.najda.backend.device.security;

import com.najda.backend.device.model.DeviceStatus;
import java.time.Instant;

/** The few facts about a device that request authentication needs. Plain data: no entity, no lazy loading. */
public record DeviceCredentials(
        Long id,
        String publicId,
        DeviceStatus status,
        int keyVersion,
        Instant previousKeyValidUntil
) {}