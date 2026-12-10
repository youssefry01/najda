package com.najda.backend.device.api;

import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The text a device incident carries for the dispatcher and for AI triage. A device cannot describe an emergency in
 * words, so this turns what it knows (who, where, how it was triggered, what its sensors read) into a plain sentence:
 * the triage reads text evidence, and a dispatcher judging a kit alarm wants the readings in front of them.
 */
public final class DeviceMessages {

    private DeviceMessages() {}

    /** The value stored on the incident as its trigger type. */
    public static String triggerType(DeviceEventType type) {
        return switch (type) {
            case BUTTON -> "BUTTON";
            case AUTO_FIRE -> "AUTO_FIRE";
            case PANEL_ALARM -> "PANEL_ALARM";
            default -> throw new IllegalArgumentException(type + " does not create an incident");
        };
    }

    /**
     * @param deviceName the unit's name
     * @param location   the registered place as one line
     * @param inputLabel the zone label of the wired input that fired, or null
     * @param readings   sensor readings, possibly empty
     */
    public static String incidentText(DeviceEventType type, IncidentCategory category, String deviceName,
                                      String location, String inputLabel, Map<String, Object> readings) {
        String unit = "device \"" + deviceName + "\" (" + location + ")";
        String sensors = describeReadings(readings);
        String tail = sensors.isEmpty() ? "" : " Sensor readings: " + sensors + ".";
        return switch (type) {
            case BUTTON -> "Emergency button pressed on " + unit + ". Category: " + category + "." + tail;
            case AUTO_FIRE -> "Automatic fire detection on " + unit + ": two independent sensors agreed." + tail;
            case PANEL_ALARM -> "The building's fire alarm panel raised an alarm"
                    + (inputLabel == null || inputLabel.isBlank() ? "" : " in zone \"" + inputLabel + "\"")
                    + ", reported by " + unit + "." + tail;
            default -> throw new IllegalArgumentException(type + " does not create an incident");
        };
    }

    /** "temperature 71.3 C, smoke level 612, flame detected": the known readings first, then any others. */
    public static String describeReadings(Map<String, Object> readings) {
        if (readings == null || readings.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        Object temp = readings.get("tempC");
        if (temp instanceof Number n) {
            parts.add(String.format(Locale.ROOT, "temperature %.1f C", n.doubleValue()));
        }
        Object smoke = readings.get("smoke");
        if (smoke instanceof Number n) {
            parts.add("smoke level " + n.longValue());
        }
        Object flame = readings.get("flame");
        if (flame instanceof Boolean b) {
            parts.add(b ? "flame detected" : "no flame detected");
        }
        for (Map.Entry<String, Object> entry : readings.entrySet()) {
            String key = entry.getKey();
            if (!key.equals("tempC") && !key.equals("smoke") && !key.equals("flame")) {
                parts.add(key + " " + entry.getValue());
            }
        }
        return String.join(", ", parts);
    }
}