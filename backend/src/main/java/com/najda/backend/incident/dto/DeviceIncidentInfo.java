package com.najda.backend.incident.dto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.incident.model.Incident;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a dispatcher needs to judge an incident raised by hardware: which unit, how it was triggered, and what its
 * sensors read at that moment. Frozen part of the API: the web console reads exactly these names.
 *
 * @param deviceId    database id of the registered device
 * @param label       the unit's name and its registered place, as one line
 * @param triggerType BUTTON, AUTO_FIRE or PANEL_ALARM
 * @param readings    sensor readings at the moment of the event (tempC, smoke, flame...), possibly empty
 */
public record DeviceIncidentInfo(Long deviceId, String label, String triggerType, Map<String, Object> readings) {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> TYPE = new TypeReference<>() {};

    /** Null for an incident a citizen reported. */
    public static DeviceIncidentInfo of(Incident incident) {
        if (incident.getDeviceId() == null) {
            return null;
        }
        return new DeviceIncidentInfo(
                incident.getDeviceId(), incident.getDeviceLabel(), incident.getDeviceTriggerType(),
                parse(incident.getDeviceReadings()));
    }

    private static Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, TYPE);
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }
}