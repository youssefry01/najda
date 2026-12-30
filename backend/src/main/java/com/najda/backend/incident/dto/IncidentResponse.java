package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.AiPriority;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.IncidentSource;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.LocationSource;
import com.najda.backend.incident.model.CancellationCategory;
import com.najda.backend.incident.model.FalseReportType;
import java.time.Instant;
import java.util.List;

public record IncidentResponse(
        Long id,
        Long citizenId,
        String citizenName,
        IncidentCategory category,
        Double latitude,
        Double longitude,
        LocationSource locationSource,
        IncidentSource source,
        String address,
        Integer injuredCount,
        IncidentStatus status,
        AiPriority aiPriority,
        Double aiConfidence,
        Long aiSuggestedDuplicateOfId, 
        Double aiDuplicateConfidence,
        List<IncidentMediaResponse> media,
        Instant createdAt,
        CancellationCategory cancellationCategory,
        String cancellationReason,
        Instant cancelledAt,
        FalseReportType falseReportType,
        Instant falseReportMarkedAt,
        com.najda.backend.incident.model.ReportedFor reportedFor,
        /** Set only for an incident raised by a registered device; null for one a citizen reported. */
        DeviceIncidentInfo device,
        /** Set only for an incident a dispatcher took over the phone; `citizenId` is then null. */
        PhoneReportInfo phoneReport,
        /** The dispatcher handling it; null while it waits for one. */
        IncidentOwnerInfo owner,
        /** The emergency model's triage (per-service levels, recommended unit types). Null until it has run. */
        AiTriageResponse aiTriage
) {}