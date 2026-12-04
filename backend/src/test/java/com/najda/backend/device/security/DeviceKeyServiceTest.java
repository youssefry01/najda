package com.najda.backend.device.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.model.DeviceStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DeviceKeyServiceTest {

    private static final Instant NOW = Instant.ofEpochSecond(1796000000L);
    private final DeviceKeyService keys = new DeviceKeyService(DeviceTestSupport.properties());

    private static DeviceCredentials device(int keyVersion, Instant previousValidUntil) {
        return new DeviceCredentials(7L, "NJD-KIT-000001", DeviceStatus.ACTIVE, keyVersion, previousValidUntil);
    }

    @Test
    void servesTheCurrentVersion() {
        Optional<String> secret = keys.secretForRequest(device(2, null), 2, NOW);
        assertEquals(Optional.of("60567d1fb033245a51438209a22570bcde99e3f6451b10350172564e7180a5ff"), secret);
    }

    @Test
    void servesThePreviousVersionOnlyWhileTheRotationGraceIsOpen() {
        DeviceCredentials rotated = device(2, NOW.plus(Duration.ofHours(1)));
        assertEquals(Optional.of("06aba574e139dd7aab9f07b18fb97c1c11b8616f5df1f54ad6a50702a3fee608"),
                keys.secretForRequest(rotated, 1, NOW));
        assertTrue(keys.secretForRequest(rotated, 1, NOW.plus(Duration.ofHours(2))).isEmpty());
    }

    @Test
    void neverServesAPreviousVersionWithoutAGrace() {
        assertTrue(keys.secretForRequest(device(2, null), 1, NOW).isEmpty());
    }

    @Test
    void neverServesTwoVersionsBackOrAFutureVersion() {
        DeviceCredentials rotated = device(3, NOW.plus(Duration.ofHours(1)));
        assertTrue(keys.secretForRequest(rotated, 1, NOW).isEmpty());
        assertTrue(keys.secretForRequest(rotated, 4, NOW).isEmpty());
    }

    @Test
    void reportsWhetherTheMasterKeyIsUsable() {
        assertTrue(keys.isConfigured());
        assertFalse(new DeviceKeyService(DeviceTestSupport.properties("", Duration.ofSeconds(120),
                Duration.ofMinutes(5), 8192)).isConfigured());
        assertFalse(new DeviceKeyService(DeviceTestSupport.properties("too-short", Duration.ofSeconds(120),
                Duration.ofMinutes(5), 8192)).isConfigured());
    }

    @Test
    void refusesToIssueASecretWithoutAMasterKey() {
        DeviceKeyService unconfigured = new DeviceKeyService(DeviceTestSupport.properties("", Duration.ofSeconds(120),
                Duration.ofMinutes(5), 8192));
        assertThrows(IllegalStateException.class, () -> unconfigured.secretFor("NJD-KIT-000001", 1));
    }
}