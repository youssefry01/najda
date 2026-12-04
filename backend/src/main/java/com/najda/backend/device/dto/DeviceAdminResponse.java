package com.najda.backend.device.dto;

import com.najda.backend.device.api.DeviceConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** A registered device as the admin console sees it. */
public record DeviceAdminResponse(
        Long id,
        String publicId,
        String name,
        String siteName,
        String building,
        String floorLabel,
        String zone,
        String address,
        Double latitude,
        Double longitude,
        Long responsibleUserId,
        String responsibleUserName,
        String status,
        boolean testMode,
        List<String> allowedCategories,
        List<String> silentCategories,
        List<String> capabilities,
        Map<Integer, String> inputLabels,
        int keyVersion,
        DeviceConfig config,
        Map<String, Object> configOverrides,
        Instant createdAt,
        Instant updatedAt,
        Instant disabledAt,
        String disabledReason,
        DeviceHealthResponse health,
        long falseAlarmsLast30Days
) {}