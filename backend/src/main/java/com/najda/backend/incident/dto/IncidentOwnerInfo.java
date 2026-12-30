package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.Incident;
import java.time.Instant;

/** The dispatcher handling an incident, and since when. */
public record IncidentOwnerInfo(Long id, String name, Instant since) {

    /** Null while nobody handles it. */
    public static IncidentOwnerInfo of(Incident incident) {
        return incident.getOwner() == null ? null
                : new IncidentOwnerInfo(incident.getOwner().getId(), incident.getOwner().getFullName(), incident.getOwnedSince());
    }
}
