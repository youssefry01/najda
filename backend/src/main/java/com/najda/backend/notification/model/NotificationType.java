package com.najda.backend.notification.model;

/**
 * Every kind of notification the system sends.
 * <ul>
 *   <li><b>urgent</b>: someone has to act now (a mission offer, a new emergency). Uses the loud Android channel
 *       (sound + heads-up) and a short time-to-live, because the message is worthless after a few minutes.</li>
 *   <li><b>time sensitive</b>: not an alarm, but the person is waiting on it (a chat message, help on its way). Sent
 *       as a high-priority push so an idle, dozing phone shows it at once. A normal-priority push is held back
 *       until the phone next wakes up, which is how one of two phones can get a chat message minutes late or never.</li>
 * </ul>
 */
public enum NotificationType {
    // --- dispatch / admin ---
    INCIDENT_NEW(true),
    INCIDENT_CANCELLED_BY_CITIZEN(false),
    MISSION_REJECTED(true),
    MISSION_WITHDRAWN(false),
    /** The dispatcher handling an incident went offline: someone else must take it now. */
    INCIDENT_UNATTENDED(true),
    INCIDENT_TAKEN_OVER(false, true),
    APPLICATION_SUBMITTED(false),

    // --- responders ---
    MISSION_OFFERED(true),
    MISSION_CANCELLED(false, true),
    

    // --- hospital ---
    PATIENT_INCOMING(true),

    // --- citizen ---
    LEGAL_UPDATED(false),
    INCIDENT_ACCEPTED(false, true),
    INCIDENT_EN_ROUTE(false, true),
    INCIDENT_ARRIVED(false, true),
    INCIDENT_RESOLVED(false),
    INCIDENT_CLOSED_FALSE_REPORT(false),
    INCIDENT_CLOSED_DUPLICATE(false),
    APPLICATION_APPROVED(false),
    APPLICATION_REJECTED(false),

    // --- registered devices: the person responsible for a device, and the admins ---
    DEVICE_OFFLINE(false),
    DEVICE_ONLINE(false),
    DEVICE_ALERT(true),

    // --- everyone in a response ---
    CHAT_MESSAGE(false, true);

    private final boolean urgent;
    private final boolean timeSensitive;

    NotificationType(boolean urgent) {
        this(urgent, urgent);
    }

    NotificationType(boolean urgent, boolean timeSensitive) {
        this.urgent = urgent;
        this.timeSensitive = timeSensitive;
    }

    public boolean isUrgent() {
        return urgent;
    }

    /** Whether the push must reach even an idle phone at once (always true for urgent ones). */
    public boolean isTimeSensitive() {
        return timeSensitive;
    }
}
