package com.najda.backend.device.dto;

import com.najda.backend.incident.model.IncidentCategory;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/**
 * Partial update: a field left out (null) is unchanged. Latitude and longitude change together or not at all. An empty
 * {@code config} map clears the device's overrides; a list or map that is present replaces the stored one.
 */
public record UpdateDeviceRequest(
        @Size(min = 1, max = 120) String name,
        @Size(min = 1, max = 120) String siteName,
        @Size(max = 120) String building,
        @Size(max = 40) String floorLabel,
        @Size(max = 120) String zone,
        @Size(max = 255) String address,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        Long responsibleUserId,
        List<IncidentCategory> allowedCategories,
        List<IncidentCategory> silentCategories,
        List<String> capabilities,
        Map<Integer, String> inputLabels,
        Map<String, Object> config
) {}