package com.najda.backend.device.api;

import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.device.model.DeviceStatus;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.Set;

/**
 * What to do with an event, decided from the device's state alone. Pure: no database, no framework, so every rule is
 * covered by plain unit tests. The service only carries out the decision.
 */
public final class DeviceEventPolicy {

    public enum Action {
        /** Record the event, do nothing else: a test, or a device that is not live yet. */
        RECORD_ONLY,
        /** The device may not report this category. */
        REJECT_CATEGORY,
        /** Open an incident, or join the one already open for this device and category. */
        OPEN_INCIDENT,
        /** Cancel the incident an earlier event of this device opened. */
        CANCEL_INCIDENT,
        /** Record the alert and tell the people responsible. */
        RECORD_ALERT
    }

    public record Decision(Action action, String detail) {}

    private DeviceEventPolicy() {}

    public static Decision decide(DeviceStatus status, boolean testMode, Set<IncidentCategory> allowedCategories,
                                  DeviceEventType type, IncidentCategory category) {
        if (type == DeviceEventType.TEST) {
            return new Decision(Action.RECORD_ONLY, "TEST_EVENT");
        }
        if (status != DeviceStatus.ACTIVE) {
            return new Decision(Action.RECORD_ONLY, "NOT_COMMISSIONED");
        }
        if (testMode) {
            return new Decision(Action.RECORD_ONLY, "TEST_MODE");
        }
        if (type.isEmergency()) {
            if (category == null || !allowedCategories.contains(category)) {
                return new Decision(Action.REJECT_CATEGORY, "CATEGORY_NOT_ALLOWED");
            }
            return new Decision(Action.OPEN_INCIDENT, null);
        }
        if (type == DeviceEventType.CANCEL) {
            return new Decision(Action.CANCEL_INCIDENT, null);
        }
        return new Decision(Action.RECORD_ALERT, null);
    }
}