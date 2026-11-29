package com.najda.backend.device.dto;

import com.najda.backend.device.model.DeviceHealth;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** The latest thing a device reported about itself. */
public record DeviceHealthResponse(
        boolean online,
        Instant lastSeenAt,
        Integer batteryPercent,
        Integer rssi,
        String firmwareVersion,
        Long uptimeSeconds,
        boolean tamper,
        List<String> faults,
        Map<String, Object> readings,
        Integer queueDepth,
        Integer configVersion
) {
    public static DeviceHealthResponse of(DeviceHealth health, Map<String, Object> readings) {
        List<String> faults = health.getFaults() == null || health.getFaults().isBlank()
                ? List.of() : Arrays.asList(health.getFaults().split(","));
        return new DeviceHealthResponse(health.isOnline(), health.getLastSeenAt(), health.getBatteryPercent(),
                health.getRssi(), health.getFirmwareVersion(), health.getUptimeSeconds(), health.isTamper(), faults,
                readings, health.getQueueDepth(), health.getConfigVersion());
    }
}