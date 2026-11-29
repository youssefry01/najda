package com.najda.backend.device.model;

/** What the server did with an event. Stored with the event, so a retried event gets the same answer back. */
public enum DeviceEventOutcome {
    INCIDENT_CREATED,    // a new incident was created
    ALREADY_ACTIVE,      // the device already has an open incident of this category; that one is returned
    INCIDENT_CANCELLED,  // a CANCEL event closed the incident
    TEST,                // test event, or the device is not commissioned yet: recorded only
    RECORDED,            // an alert was recorded and the people responsible were told
    REJECTED             // refused (for example: category not allowed); see the detail column
}