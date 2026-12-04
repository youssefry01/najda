package com.najda.backend.device.dto;

import com.najda.backend.incident.model.IncidentCategory;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/**
 * Registers a device. The location must be inside Egypt and is the position every incident of this device uses.
 *
 * @param responsibleUserId the person who answers for the device: incidents are filed under them and they get its alerts
 * @param allowedCategories what the device may report (MEDICAL, POLICE, FIRE)
 * @param silentCategories  categories whose button gives no sound or light on the unit; must be allowed ones
 * @param capabilities      what is fitted: BUTTONS, HEAT, SMOKE, FLAME, PANEL, TAMPER
 * @param inputLabels       panel or sensor input number (0-255) to zone label, for sites that wire several relays
 * @param config            optional overrides of the server-driven config for this device only
 */
public record RegisterDeviceRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 120) String siteName,
        @Size(max = 120) String building,
        @Size(max = 40) String floorLabel,
        @Size(max = 120) String zone,
        @Size(max = 255) String address,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        @NotNull Long responsibleUserId,
        @NotEmpty List<IncidentCategory> allowedCategories,
        List<IncidentCategory> silentCategories,
        List<String> capabilities,
        Map<Integer, String> inputLabels,
        Map<String, Object> config
) {}