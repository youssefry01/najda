package com.najda.backend.incident.service;

import com.najda.backend.incident.dto.AiTriageResponse;
import com.najda.backend.incident.dto.DeviceIncidentInfo;
import com.najda.backend.incident.dto.IncidentMediaResponse;
import com.najda.backend.incident.dto.IncidentOwnerInfo;
import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.PhoneReportInfo;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.repository.IncidentMediaRepository;
import java.util.List;
import org.springframework.stereotype.Component;

/** Turns an incident into what the clients see. */
@Component
public class IncidentMapper {

    private final IncidentMediaRepository mediaRepository;

    public IncidentMapper(IncidentMediaRepository mediaRepository) {
        this.mediaRepository = mediaRepository;
    }

    public IncidentResponse toResponse(Incident incident) {
        List<IncidentMediaResponse> media = mediaRepository.findByIncidentId(incident.getId()).stream()
                .map(m -> new IncidentMediaResponse(
                        m.getId(), m.getMediaType(), m.getTextContent(), m.getUploadedAt(), m.getUpdatedAt(),
                        m.getTranscript(), m.getTranscriptStatus(), m.getTranscriptLanguage(), m.getTranscriptAr()))
                .toList();

        return new IncidentResponse(
                incident.getId(),
                incident.getCitizen() == null ? null : incident.getCitizen().getId(),
                incident.getCitizen() == null ? incident.getCallerName() : incident.getCitizen().getFullName(),
                incident.getCategory(), incident.getLatitude(), incident.getLongitude(),
                incident.getLocationSource(), incident.getSource(), incident.getAddress(), incident.getInjuredCount(),
                incident.getStatus(), incident.getAiPriority(), incident.getAiConfidence(),
                incident.getAiSuggestedDuplicateOf() == null ? null : incident.getAiSuggestedDuplicateOf().getId(),
                incident.getAiDuplicateConfidence(), media, incident.getCreatedAt(),
                incident.getCancellationCategory(), incident.getCancellationReason(), incident.getCancelledAt(),
                incident.getFalseReportType(), incident.getFalseReportMarkedAt(), incident.getReportedFor(),
                DeviceIncidentInfo.of(incident),
                PhoneReportInfo.of(incident),
                IncidentOwnerInfo.of(incident),
                AiTriageResponse.from(incident.getAiTriage(), incident.getAiTriageAt()));
    }
}
