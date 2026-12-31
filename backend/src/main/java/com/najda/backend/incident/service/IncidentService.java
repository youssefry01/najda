package com.najda.backend.incident.service;

import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.SubmitIncidentRequest;
import com.najda.backend.incident.model.CancellationCategory;
import com.najda.backend.incident.model.FalseReportType;
import com.najda.backend.incident.dto.DeviceIncidentCommand;
import com.najda.backend.incident.dto.DeviceSubmitResult;
import java.util.List;
import java.util.Optional;

public interface IncidentService {
    List<IncidentResponse> getAll();

    /** Creates the Incident and its initial TEXT-type IncidentMedia entry
        together, in one call -- matches the citizen app's actual flow:
        the text message IS part of submission, not a separate step. */
    IncidentResponse submit(Long citizenId, SubmitIncidentRequest request);

    /** Opens an incident for a registered device, or returns the one already open for that device and category.
        The device module has already authenticated the device; the position is the device's registered one. */
    DeviceSubmitResult submitFromDevice(DeviceIncidentCommand command);

    /** Cancels an incident a device raised ("submitted by mistake"), on behalf of the person it is filed under.
        Same rules as a citizen's cancel: refused once a unit has arrived. */
    IncidentResponse cancelFromDevice(Long deviceId, Long incidentId);

    /** The incident this citizen already created for a client request id, if there is one. */
    Optional<IncidentResponse> findByClientRequestId(Long citizenId, String clientRequestId);

    IncidentResponse updateInjuredCount(Long callerId, Long incidentId, Integer injuredCount);

    /** The citizen who reported it, or dispatch for a phone report. Allowed until a unit has arrived on scene. Requires a reason category
        (plus text for OTHER), and stands down any unit that was offered or already heading out. */
    IncidentResponse cancel(Long citizenId, Long incidentId, CancellationCategory category, String details);

    IncidentResponse completeIncident(Long callerId, Long incidentId);

    List<IncidentResponse> getQueue();

    List<IncidentResponse> getActive();

    List<IncidentResponse> getMine(Long citizenId);

    IncidentResponse getById(Long callerId, Long incidentId);

    IncidentResponse markDuplicate(Long callerId, Long incidentId, Long canonicalIncidentId);
    
    /** Dispatcher or admin. Records the incident as a false report (a strike on its caller). If the
    incident is still live and no unit has arrived, also stands its units down and closes it. */
    IncidentResponse markFalseReport(Long callerId, Long incidentId, FalseReportType type);

    /** Admin only. Removes the mark and its strike -- the incident itself stays closed. */
    IncidentResponse clearFalseReport(Long callerId, Long incidentId);
    
    IncidentResponse dismissDuplicateSuggestion(Long callerId, Long incidentId);

    void retryAiPriority(Long incidentId);

    void deleteIncident(Long incidentId);
}