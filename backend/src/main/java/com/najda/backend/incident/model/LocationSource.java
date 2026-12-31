package com.najda.backend.incident.model;

public enum LocationSource {
    GPS, MANUAL_PIN,
    /** A registered device's installed position. Set by the server only; a client can never choose it. */
    FIXED_INSTALLATION,
    /** Placed by a dispatcher from what a phone caller said. Set by the server only. */
    DISPATCHER_PIN
}