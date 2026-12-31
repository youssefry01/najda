package com.najda.backend.incident.timeline;

/** Everything the timeline of an incident records. Clients translate these names. */
public enum IncidentEventType {
    REPORTED,
    EDITED,

    TAKEN,
    TAKEN_OVER,
    RELEASED,
    /** The owner's console closed or lost its connection: the system gave the incident back to the queue. */
    OWNER_LOST,

    UNIT_ASSIGNED,
    UNIT_ACCEPTED,
    UNIT_REJECTED,
    UNIT_WITHDREW,
    UNIT_EN_ROUTE,
    UNIT_ARRIVED,
    UNIT_FINISHED,
    ASSIGNMENT_CANCELLED,

    MARKED_DUPLICATE,
    MARKED_FALSE_REPORT,
    FALSE_REPORT_CLEARED,
    CANCELLED,
    RESOLVED
}
