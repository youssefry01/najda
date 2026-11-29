package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeviceConfigFactoryTest {

    private static final DeviceProperties.Config DEFAULTS =
            new DeviceProperties.Config(2000, 5000, 30, 60, 60, 8, 10, 2.0, 3, 30, 60);
    private static final int MAX_HEARTBEAT = 90;

    private static Map<String, Object> overrides(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static String normalize(Map<String, Object> map) {
        return DeviceConfigFactory.normalizeOverrides(DEFAULTS, map, MAX_HEARTBEAT);
    }

    @Test
    void withoutOverridesTheDefaultsApply() {
        DeviceConfig config = DeviceConfigFactory.build(DEFAULTS, null,
                List.of(IncidentCategory.POLICE), false, 4);
        assertEquals(2000, config.holdMs());
        assertEquals(5000, config.cancelHoldMs());
        assertEquals(60, config.heartbeatSec());
        assertEquals(2.0, config.smokeFactor());
        assertEquals(List.of("POLICE"), config.silentCategories());
        assertEquals(4, config.configVersion());
    }

    @Test
    void theDevicesOwnOverridesWin() {
        String json = normalize(overrides("heatFixedC", 85, "smokeFactor", 3.5));
        DeviceConfig config = DeviceConfigFactory.build(DEFAULTS, json, List.of(), true, 7);
        assertEquals(85, config.heatFixedC());
        assertEquals(3.5, config.smokeFactor());
        assertEquals(2000, config.holdMs());
        assertTrue(config.testMode());
    }

    @Test
    void silentCategoriesAreSortedNames() {
        DeviceConfig config = DeviceConfigFactory.build(DEFAULTS, null,
                List.of(IncidentCategory.POLICE, IncidentCategory.FIRE), false, 1);
        assertEquals(List.of("FIRE", "POLICE"), config.silentCategories());
    }

    @Test
    void emptyOverridesAreStoredAsNothing() {
        assertNull(normalize(null));
        assertNull(normalize(Map.of()));
    }

    @Test
    void refusesAnUnknownKey() {
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("turboMode", 1)));
    }

    @Test
    void refusesANonNumber() {
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", "2000")));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", true)));
    }

    @Test
    void refusesAValueOutOfItsSafeRange() {
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", 200)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", 60000)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("heatFixedC", 20)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("heatFixedC", 500)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("smokeFactor", 1.0)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("flameSamples", 0)));
    }

    @Test
    void wholeNumbersOnlyForIntegerKeys() {
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", 2500.5)));
        assertEquals("{\"holdMs\":2500}", normalize(overrides("holdMs", 2500.0)));
    }

    @Test
    void theHeartbeatCannotBeSlowerThanTheOfflineThresholdAllows() {
        assertEquals("{\"heartbeatSec\":90}", normalize(overrides("heartbeatSec", 90)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("heartbeatSec", 91)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("heartbeatSec", 5)));
    }

    @Test
    void cancellingMustTakeLongerThanSending() {
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("holdMs", 6000)));
        assertThrows(IllegalArgumentException.class, () -> normalize(overrides("cancelHoldMs", 1500)));
        assertEquals("{\"holdMs\":3000,\"cancelHoldMs\":8000}",
                normalize(overrides("holdMs", 3000, "cancelHoldMs", 8000)));
    }

    @Test
    void brokenStoredOverridesFallBackToDefaults() {
        DeviceConfig config = DeviceConfigFactory.build(DEFAULTS, "{not json", List.of(), false, 1);
        assertEquals(2000, config.holdMs());
    }
}