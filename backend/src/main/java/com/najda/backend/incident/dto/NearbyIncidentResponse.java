package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.IncidentStatus;
import java.time.Instant;

/** An open incident close to where a caller says something happened: maybe the same one. */
public record NearbyIncidentResponse(
        Long id, IncidentCategory category, IncidentStatus status, String address, String message,
        long distanceMeters, Instant createdAt) {}
