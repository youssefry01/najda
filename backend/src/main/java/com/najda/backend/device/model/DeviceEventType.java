package com.najda.backend.device.model;

/** Every kind of event a device can send to POST /api/devices/{id}/events. Names are part of the frozen v1 contract. */
public enum DeviceEventType {
    // Emergencies: create (or join) an incident.
    BUTTON,         // a person held an emergency button; the event carries the category
    AUTO_FIRE,      // two independent sensors agreed (always FIRE)
    PANEL_ALARM,    // the building's certified fire panel closed its alarm contact (always FIRE)

    // Control.
    CANCEL,         // the person who pressed asks to cancel a mistaken report
    TEST,           // commissioning or monthly test: recorded, never dispatched

    // Alerts for the site contact and admins: never create an incident.
    PRE_ALARM,      // a single sensor stayed over its threshold, no second signal yet
    TAMPER,         // the enclosure was opened
    PROBE_FAULT,    // the heat probe is disconnected or broken
    PANEL_FAULT,    // the fire panel reports a fault
    SENSOR_FAULT;   // any other sensor problem

    public boolean isEmergency() {
        return this == BUTTON || this == AUTO_FIRE || this == PANEL_ALARM;
    }

    public boolean isAlert() {
        return this == PRE_ALARM || this == TAMPER || this == PROBE_FAULT
                || this == PANEL_FAULT || this == SENSOR_FAULT;
    }
}