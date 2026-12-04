package com.najda.backend.device.security;

import com.najda.backend.device.config.DeviceProperties;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Hands out device secrets. Nothing is stored per device: a secret is derived from the master key, the device's public
 * id and its key version, so rotating a key is just bumping a number, and a database leak reveals no device secret.
 */
@Service
public class DeviceKeyService {

    private static final Logger log = LoggerFactory.getLogger(DeviceKeyService.class);

    private final DeviceProperties properties;

    public DeviceKeyService(DeviceProperties properties) {
        this.properties = properties;
        if (properties.masterKey() == null || properties.masterKey().isBlank()) {
            log.warn("najda.device.master-key is not set: device endpoints answer 503 until DEVICE_KEY_MASTER is configured");
        } else if (!properties.masterKeyConfigured()) {
            log.warn("najda.device.master-key is shorter than {} characters: device endpoints answer 503",
                    DeviceProperties.MIN_MASTER_KEY_LENGTH);
        }
    }

    public boolean isConfigured() {
        return properties.masterKeyConfigured();
    }

    /** The secret for one device and key version. Shown to an admin once, when the device is registered or rotated. */
    public String secretFor(String publicId, int keyVersion) {
        if (!properties.masterKeyConfigured()) {
            throw new IllegalStateException("najda.device.master-key is not configured");
        }
        return DeviceSigning.deriveSecret(properties.masterKey(), publicId, keyVersion);
    }

    /**
     * The secret a request claiming {@code claimedKeyVersion} may be checked with, or empty if that version is not
     * usable: only the current version, or the one just before it while the rotation grace period lasts.
     */
    public Optional<String> secretForRequest(DeviceCredentials device, int claimedKeyVersion, Instant now) {
        if (claimedKeyVersion == device.keyVersion()) {
            return Optional.of(secretFor(device.publicId(), claimedKeyVersion));
        }
        boolean previousVersion = claimedKeyVersion == device.keyVersion() - 1;
        boolean graceStillOpen = device.previousKeyValidUntil() != null && now.isBefore(device.previousKeyValidUntil());
        if (previousVersion && graceStillOpen) {
            return Optional.of(secretFor(device.publicId(), claimedKeyVersion));
        }
        return Optional.empty();
    }
}