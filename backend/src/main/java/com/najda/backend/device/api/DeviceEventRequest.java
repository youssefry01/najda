package com.najda.backend.device.api;

import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.Map;

/**
 * A validated event from a device (the body of POST /api/devices/{id}/events). Built by {@link DevicePayloadParser};
 * every field is already range-checked.
 *
 * @param eventId        chosen by the device; 8-64 letters, digits, '-' or '_'. The idempotency key.
 * @param category       required for BUTTON; FIRE (or absent) for AUTO_FIRE and PANEL_ALARM; ignored otherwise
 * @param inputId        wired input that fired (PANEL_ALARM, PANEL_FAULT), or null
 * @param cancelsEventId for CANCEL: the event being cancelled
 * @param triggeredAt    the device's clock in epoch seconds, or null. Informational only.
 * @param seq            the device's persisted event counter, or null
 * @param readings       sensor readings; never null
 */
public record DeviceEventRequest(
        String eventId,
        DeviceEventType type,
        IncidentCategory category,
        Integer inputId,
        String cancelsEventId,
        Long triggeredAt,
        Long seq,
        Map<String, Object> readings,
        Integer battery,
        Integer rssi,
        String firmware
) {}