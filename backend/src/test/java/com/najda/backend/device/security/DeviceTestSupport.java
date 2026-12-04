package com.najda.backend.device.security;

import com.najda.backend.device.config.DeviceProperties;
import java.time.Duration;

/** Shared fixtures of the device security tests. */
final class DeviceTestSupport {

    /** At least 32 characters, like the real DEVICE_KEY_MASTER. */
    static final String MASTER_KEY = "test-master-key-0123456789-ABCDEFGHIJKLMNOP";

    private DeviceTestSupport() {}

    static DeviceProperties properties() {
        return properties(MASTER_KEY, Duration.ofSeconds(120), Duration.ofMinutes(5), 8192);
    }

    static DeviceProperties properties(String masterKey, Duration clockSkew, Duration nonceTtl, int maxBodyBytes) {
        return new DeviceProperties(masterKey, "NJD-KIT", clockSkew, nonceTtl, Duration.ofMinutes(3),
                Duration.ofHours(24), maxBodyBytes, 30, 10, false,
                new DeviceProperties.Config(2000, 5000, 30, 60, 60, 8, 10, 2.0, 3, 30, 60));
    }
}