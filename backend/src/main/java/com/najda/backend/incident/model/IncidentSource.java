package com.najda.backend.incident.model;

public enum IncidentSource {
    CITIZEN_APP,
    SENSOR_DEVICE,
    /** Written down by a dispatcher during a phone call; the caller has no account. */
    PHONE_CALL
}