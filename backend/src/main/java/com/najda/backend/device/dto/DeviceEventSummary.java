package com.najda.backend.device.dto;

import com.najda.backend.device.model.DeviceEvent;
import java.time.Instant;
import java.util.Map;

/** One row of a device's event history, for the admin console. */
public record DeviceEventSummary(
        String eventId,
        String type,
        String category,
        String outcome,
        String detail,
        Long incidentId,
        Instant receivedAt,
        Instant triggeredAt,
        Map<String, Object> readings
) {
    public static DeviceEventSummary of(DeviceEvent event, Map<String, Object> readings) {
        return new DeviceEventSummary(event.getEventId(), event.getEventType().name(),
                event.getCategory() == null ? null : event.getCategory().name(), event.getOutcome().name(),
                event.getDetail(), event.getIncidentId(), event.getReceivedAt(), event.getTriggeredAt(), readings);
    }
}