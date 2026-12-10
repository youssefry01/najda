package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.api.DeviceEventPolicy.Action;
import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.device.model.DeviceStatus;
import com.najda.backend.incident.model.IncidentCategory;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeviceEventPolicyTest {

    private static final Set<IncidentCategory> ALL = EnumSet.allOf(IncidentCategory.class);

    private static DeviceEventPolicy.Decision live(DeviceEventType type, IncidentCategory category, Set<IncidentCategory> allowed) {
        return DeviceEventPolicy.decide(DeviceStatus.ACTIVE, false, allowed, type, category);
    }

    @Test
    void aTestEventIsNeverActedOnWhateverTheDeviceState() {
        assertEquals(Action.RECORD_ONLY, live(DeviceEventType.TEST, null, ALL).action());
        assertEquals("TEST_EVENT", live(DeviceEventType.TEST, null, ALL).detail());
    }

    @Test
    void aDeviceThatIsNotCommissionedOnlyRecords() {
        DeviceEventPolicy.Decision decision = DeviceEventPolicy.decide(
                DeviceStatus.PROVISIONED, true, ALL, DeviceEventType.BUTTON, IncidentCategory.FIRE);
        assertEquals(Action.RECORD_ONLY, decision.action());
        assertEquals("NOT_COMMISSIONED", decision.detail());
    }

    @Test
    void testModeOnALiveDeviceOnlyRecords() {
        DeviceEventPolicy.Decision decision = DeviceEventPolicy.decide(
                DeviceStatus.ACTIVE, true, ALL, DeviceEventType.BUTTON, IncidentCategory.FIRE);
        assertEquals(Action.RECORD_ONLY, decision.action());
        assertEquals("TEST_MODE", decision.detail());
    }

    @Test
    void testModeAlsoSilencesAlertsAndCancels() {
        assertEquals(Action.RECORD_ONLY, DeviceEventPolicy.decide(DeviceStatus.ACTIVE, true, ALL, DeviceEventType.TAMPER, null).action());
        assertEquals(Action.RECORD_ONLY, DeviceEventPolicy.decide(DeviceStatus.ACTIVE, true, ALL, DeviceEventType.CANCEL, null).action());
    }

    @Test
    void aLiveDeviceOpensAnIncidentForAnAllowedCategory() {
        assertEquals(Action.OPEN_INCIDENT, live(DeviceEventType.BUTTON, IncidentCategory.MEDICAL, ALL).action());
        assertEquals(Action.OPEN_INCIDENT, live(DeviceEventType.AUTO_FIRE, IncidentCategory.FIRE, ALL).action());
        assertEquals(Action.OPEN_INCIDENT, live(DeviceEventType.PANEL_ALARM, IncidentCategory.FIRE, ALL).action());
    }

    @Test
    void aCategoryTheDeviceMayNotReportIsRejected() {
        Set<IncidentCategory> fireOnly = EnumSet.of(IncidentCategory.FIRE);
        DeviceEventPolicy.Decision police = live(DeviceEventType.BUTTON, IncidentCategory.POLICE, fireOnly);
        assertEquals(Action.REJECT_CATEGORY, police.action());
        assertEquals("CATEGORY_NOT_ALLOWED", police.detail());

        Set<IncidentCategory> noFire = EnumSet.of(IncidentCategory.MEDICAL);
        assertEquals(Action.REJECT_CATEGORY, live(DeviceEventType.AUTO_FIRE, IncidentCategory.FIRE, noFire).action());
    }

    @Test
    void cancelsAndAlertsAreRoutedToTheirOwnActions() {
        assertEquals(Action.CANCEL_INCIDENT, live(DeviceEventType.CANCEL, null, ALL).action());
        for (DeviceEventType alert : new DeviceEventType[] {DeviceEventType.PRE_ALARM, DeviceEventType.TAMPER,
                DeviceEventType.PROBE_FAULT, DeviceEventType.PANEL_FAULT, DeviceEventType.SENSOR_FAULT}) {
            assertEquals(Action.RECORD_ALERT, live(alert, null, ALL).action());
        }
    }

    @Test
    void everyEventTypeIsEitherAnEmergencyTheCancelTheTestOrAnAlert() {
        for (DeviceEventType type : DeviceEventType.values()) {
            boolean classified = type.isEmergency() || type.isAlert()
                    || type == DeviceEventType.CANCEL || type == DeviceEventType.TEST;
            assertTrue(classified, type + " is not handled by the policy");
        }
    }
}