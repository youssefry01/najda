package com.najda.backend.device.api;

import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.MissionStatus;
import java.util.Collection;

/**
 * Turns an incident's status and its missions into the few states a kit can show on its display. Names are part of the
 * frozen v1 contract: RECEIVED, UNIT_ASSIGNED, UNIT_EN_ROUTE, UNIT_ARRIVED, CLOSED, CANCELLED.
 */
public final class DeviceStatusMapper {

    private DeviceStatusMapper() {}

    public static String state(IncidentStatus incident, Collection<MissionStatus> missions) {
        if (incident == IncidentStatus.CANCELLED) {
            return "CANCELLED";
        }
        if (incident == IncidentStatus.RESOLVED) {
            return "CLOSED";
        }
        if (missions.contains(MissionStatus.ARRIVED) || missions.contains(MissionStatus.COMPLETED)) {
            return "UNIT_ARRIVED";
        }
        if (missions.contains(MissionStatus.EN_ROUTE) || missions.contains(MissionStatus.ACCEPTED)) {
            return "UNIT_EN_ROUTE";
        }
        if (missions.contains(MissionStatus.OFFERED)
                || incident == IncidentStatus.ASSIGNED || incident == IncidentStatus.IN_PROGRESS) {
            return "UNIT_ASSIGNED";
        }
        return "RECEIVED";
    }

    public static boolean isOpen(IncidentStatus status) {
        return status != IncidentStatus.CANCELLED && status != IncidentStatus.RESOLVED;
    }
}