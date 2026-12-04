package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeviceMessagesTest {

    private static Map<String, Object> readings() {
        Map<String, Object> readings = new LinkedHashMap<>();
        readings.put("battery", 94);
        readings.put("flame", true);
        readings.put("smoke", 612L);
        readings.put("tempC", 71.25);
        return readings;
    }

    @Test
    void describesKnownReadingsFirstInAFixedOrder() {
        assertEquals("temperature 71.3 C, smoke level 612, flame detected, battery 94",
                DeviceMessages.describeReadings(readings()));
    }

    @Test
    void noReadingsNoSentence() {
        assertEquals("", DeviceMessages.describeReadings(Map.of()));
        assertEquals("", DeviceMessages.describeReadings(null));
    }

    @Test
    void aButtonMessageNamesTheUnitThePlaceAndTheCategory() {
        String text = DeviceMessages.incidentText(DeviceEventType.BUTTON, IncidentCategory.MEDICAL,
                "Gate 2 kit", "Compound A, Building B", null, Map.of());
        assertEquals("Emergency button pressed on device \"Gate 2 kit\" (Compound A, Building B). Category: MEDICAL.", text);
    }

    @Test
    void anAutomaticFireMessageCarriesTheReadings() {
        String text = DeviceMessages.incidentText(DeviceEventType.AUTO_FIRE, IncidentCategory.FIRE,
                "Kitchen kit", "Mall, Floor 2", null, readings());
        assertTrue(text.startsWith("Automatic fire detection on device \"Kitchen kit\" (Mall, Floor 2): two independent sensors agreed."));
        assertTrue(text.contains("Sensor readings: temperature 71.3 C, smoke level 612, flame detected, battery 94."));
    }

    @Test
    void aPanelAlarmMessageNamesTheZone() {
        String text = DeviceMessages.incidentText(DeviceEventType.PANEL_ALARM, IncidentCategory.FIRE,
                "Panel gateway", "Hospital, Basement", "Generator room", Map.of());
        assertEquals("The building's fire alarm panel raised an alarm in zone \"Generator room\", "
                + "reported by device \"Panel gateway\" (Hospital, Basement).", text);
    }

    @Test
    void aPanelAlarmWithoutAZoneLabelSaysNothingAboutAZone() {
        String text = DeviceMessages.incidentText(DeviceEventType.PANEL_ALARM, IncidentCategory.FIRE,
                "Panel gateway", "Hospital", " ", Map.of());
        assertEquals("The building's fire alarm panel raised an alarm, reported by device \"Panel gateway\" (Hospital).", text);
    }

    @Test
    void theTriggerTypeIsStoredAsTheEventName() {
        assertEquals("BUTTON", DeviceMessages.triggerType(DeviceEventType.BUTTON));
        assertEquals("AUTO_FIRE", DeviceMessages.triggerType(DeviceEventType.AUTO_FIRE));
        assertEquals("PANEL_ALARM", DeviceMessages.triggerType(DeviceEventType.PANEL_ALARM));
    }

    @Test
    void eventsThatDoNotCreateIncidentsHaveNoMessage() {
        assertThrows(IllegalArgumentException.class, () -> DeviceMessages.triggerType(DeviceEventType.TAMPER));
        assertThrows(IllegalArgumentException.class, () -> DeviceMessages.incidentText(DeviceEventType.CANCEL,
                null, "x", "y", null, Map.of()));
    }
}