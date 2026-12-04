package com.najda.backend.device.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Builds the config a device receives (global defaults, then the device's own overrides on top) and validates the
 * overrides an admin sets. Every value has a safe range: a typo in an admin screen must never be able to make a unit
 * trigger on a single press, or stop reporting.
 */
public final class DeviceConfigFactory {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private record IntRange(int min, int max) {}

    /** The only keys an override may set, with their allowed ranges. The upper bound of heartbeatSec is dynamic. */
    private static final Map<String, IntRange> INT_KEYS = Map.of(
            "holdMs", new IntRange(1000, 10_000),
            "cancelHoldMs", new IntRange(1000, 20_000),
            "cancelWindowSec", new IntRange(5, 300),
            "heatFixedC", new IntRange(30, 200),
            "heatRiseCPerMin", new IntRange(1, 60),
            "heatConfirmSec", new IntRange(1, 120),
            "flameSamples", new IntRange(1, 20),
            "twoOfThreeWindowSec", new IntRange(5, 300),
            "preAlarmSec", new IntRange(10, 600));

    private static final double SMOKE_MIN = 1.1;
    private static final double SMOKE_MAX = 10.0;
    private static final int HEARTBEAT_MIN = 15;

    private DeviceConfigFactory() {}

    /** The effective config: defaults, overridden by the device's stored overrides. */
    @SuppressWarnings("null")
    public static DeviceConfig build(DeviceProperties.Config defaults, String overridesJson,
                                     Collection<IncidentCategory> silentCategories, boolean testMode, int configVersion) {
        Map<String, Object> o = parseOverrides(overridesJson);
        return new DeviceConfig(
                intOf(o, "holdMs", defaults.holdMs()),
                intOf(o, "cancelHoldMs", defaults.cancelHoldMs()),
                intOf(o, "cancelWindowSec", defaults.cancelWindowSec()),
                intOf(o, "heartbeatSec", defaults.heartbeatSec()),
                intOf(o, "heatFixedC", defaults.heatFixedC()),
                intOf(o, "heatRiseCPerMin", defaults.heatRiseCPerMin()),
                intOf(o, "heatConfirmSec", defaults.heatConfirmSec()),
                o.get("smokeFactor") instanceof Number n ? n.doubleValue() : defaults.smokeFactor(),
                intOf(o, "flameSamples", defaults.flameSamples()),
                intOf(o, "twoOfThreeWindowSec", defaults.twoOfThreeWindowSec()),
                intOf(o, "preAlarmSec", defaults.preAlarmSec()),
                silentCategories.stream().map(Enum::name).sorted().collect(Collectors.toList()),
                testMode,
                configVersion);
    }

    /**
     * Validates the overrides an admin wants to store and returns them as compact JSON (null when empty).
     *
     * @param maxHeartbeatSec the longest heartbeat interval that still keeps a healthy device from being marked offline
     * @throws IllegalArgumentException with a message an admin can act on
     */
    public static String normalizeOverrides(DeviceProperties.Config defaults, Map<String, Object> overrides,
                                            int maxHeartbeatSec) {
        if (overrides == null || overrides.isEmpty()) {
            return null;
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : overrides.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (!(value instanceof Number number)) {
                throw new IllegalArgumentException("Config value '" + key + "' must be a number");
            }
            if (key.equals("smokeFactor")) {
                double d = number.doubleValue();
                if (d < SMOKE_MIN || d > SMOKE_MAX) {
                    throw new IllegalArgumentException("smokeFactor must be between " + SMOKE_MIN + " and " + SMOKE_MAX);
                }
                clean.put(key, d);
            } else if (key.equals("heartbeatSec")) {
                clean.put(key, wholeNumber(key, number, HEARTBEAT_MIN, maxHeartbeatSec));
            } else if (INT_KEYS.containsKey(key)) {
                IntRange range = INT_KEYS.get(key);
                clean.put(key, wholeNumber(key, number, range.min(), range.max()));
            } else {
                throw new IllegalArgumentException("Unknown config key '" + key + "'");
            }
        }

        // The effective result must make sense as a whole.
        DeviceConfig effective = build(defaults, toJson(clean), List.of(), false, 0);
        if (effective.cancelHoldMs() <= effective.holdMs()) {
            throw new IllegalArgumentException("cancelHoldMs must be longer than holdMs");
        }
        return toJson(clean);
    }

    public static Map<String, Object> parseOverrides(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }

    private static int wholeNumber(String key, Number number, int min, int max) {
        double d = number.doubleValue();
        if (d != Math.rint(d)) {
            throw new IllegalArgumentException(key + " must be a whole number");
        }
        int value = (int) d;
        if (value < min || value > max) {
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        }
        return value;
    }

    private static int intOf(Map<String, Object> overrides, String key, int fallback) {
        return overrides.get(key) instanceof Number n ? n.intValue() : fallback;
    }

    private static String toJson(Map<String, Object> map) {
        try {
            return MAPPER.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}