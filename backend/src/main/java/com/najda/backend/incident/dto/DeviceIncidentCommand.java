package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.IncidentCategory;

/**
 * Everything the incident module needs to open an incident for a registered device. Built by the device module, which
 * has already authenticated the device and checked its category; the location is the device's registered position.
 *
 * @param responsibleUserId the person the incident is filed under (the device's responsible user)
 * @param deviceLabel       the unit's name and place, shown to dispatch
 * @param triggerType       BUTTON, AUTO_FIRE or PANEL_ALARM
 * @param readingsJson      sensor readings at the moment of the event, as a JSON object (may be null)
 * @param message           text for the dispatcher and the AI triage (what triggered, where, with which readings)
 * @param clientRequestId   the device event id: makes the submission idempotent
 */
public record DeviceIncidentCommand(
        Long responsibleUserId,
        Long deviceId,
        String deviceLabel,
        IncidentCategory category,
        double latitude,
        double longitude,
        String address,
        String triggerType,
        String readingsJson,
        String message,
        String clientRequestId
) {}