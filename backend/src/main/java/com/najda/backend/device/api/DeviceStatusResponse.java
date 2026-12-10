package com.najda.backend.device.api;

/**
 * The answer to GET /api/devices/{id}/status, polled by the unit to show "help is on the way".
 *
 * @param incident  the newest incident of this device, open or closed in the last 10 minutes; null when there is none
 * @param openCount how many incidents of this device are open right now
 */
public record DeviceStatusResponse(long serverTime, String deviceStatus, boolean testMode,
                                   IncidentState incident, int openCount) {

    /**
     * @param state      RECEIVED, UNIT_ASSIGNED, UNIT_EN_ROUTE, UNIT_ARRIVED, CLOSED or CANCELLED
     * @param etaSeconds reserved: always null in v1 (the backend does not compute an ETA yet)
     */
    public record IncidentState(Long incidentId, String category, String state, Integer etaSeconds) {}
}