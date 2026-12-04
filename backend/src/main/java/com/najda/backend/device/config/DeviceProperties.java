package com.najda.backend.device.config;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the device module ({@code najda.device.*}).
 *
 * @param masterKey            the key every device secret is derived from (min 32 characters). Never stored per device.
 *                             While empty the device endpoints answer 503, so the rest of the app still starts.
 * @param publicIdPrefix       prefix of generated device ids ("NJD-KIT" gives NJD-KIT-000123).
 * @param clockSkew            how far a request timestamp may differ from server time.
 * @param nonceTtl             how long a used nonce is remembered; must be longer than twice {@code clockSkew}.
 * @param offlineAfter         silence after which a commissioned device is marked offline.
 * @param keyRotationGrace     how long the previous key version still works after a rotation.
 * @param maxBodyBytes         largest accepted request body.
 * @param verboseAuthErrors    adds the precise reason to 401 responses. For bring-up only: keep it off in production.
 * @param config               defaults of the server-driven config returned to devices with every heartbeat.
 */
@Validated
@ConfigurationProperties(prefix = "najda.device")
public record DeviceProperties(
        @DefaultValue("") String masterKey,
        @DefaultValue("NJD-KIT") @Pattern(regexp = "[A-Z0-9-]{2,20}", message = "must be 2-20 characters: A-Z, 0-9, '-'") String publicIdPrefix,
        @DefaultValue("120s") Duration clockSkew,
        @DefaultValue("5m") Duration nonceTtl,
        @DefaultValue("3m") Duration offlineAfter,
        @DefaultValue("24h") Duration keyRotationGrace,
        @DefaultValue("8192") @Positive int maxBodyBytes,
        @DefaultValue("30") @Positive int maxEventsPerMinute,
        @DefaultValue("10") @Positive int maxHeartbeatsPerMinute,
        @DefaultValue("false") boolean verboseAuthErrors,
        @DefaultValue Config config
) {

    public static final int MIN_MASTER_KEY_LENGTH = 32;

    public boolean masterKeyConfigured() {
        return masterKey != null && masterKey.length() >= MIN_MASTER_KEY_LENGTH;
    }

    /**
     * Defaults of the config a device receives. Per-device overrides (stored on the device row) win over these.
     * The firmware keeps the same numbers compiled in and uses them until it has received a config.
     */
    public record Config(
            @DefaultValue("2000") @Positive int holdMs,
            @DefaultValue("5000") @Positive int cancelHoldMs,
            @DefaultValue("30") @Positive int cancelWindowSec,
            @DefaultValue("60") @Positive int heartbeatSec,
            @DefaultValue("60") @Positive int heatFixedC,
            @DefaultValue("8") @Positive int heatRiseCPerMin,
            @DefaultValue("10") @Positive int heatConfirmSec,
            @DefaultValue("2.0") double smokeFactor,
            @DefaultValue("3") @Positive int flameSamples,
            @DefaultValue("30") @Positive int twoOfThreeWindowSec,
            @DefaultValue("60") @Positive int preAlarmSec
    ) {
    }
}