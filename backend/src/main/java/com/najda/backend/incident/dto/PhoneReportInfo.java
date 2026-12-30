package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.Incident;

/**
 * Marks an incident that was reported by phone. The caller's number is not here: like a citizen's, it is personal
 * data that only dispatch may read, through the caller-contact endpoint.
 *
 * @param takenBy the dispatcher who took the call
 */
public record PhoneReportInfo(String takenBy) {

    /** Null for an incident that was not reported by phone. */
    public static PhoneReportInfo of(Incident incident) {
        return incident.getReportedBy() == null ? null : new PhoneReportInfo(incident.getReportedBy().getFullName());
    }
}
