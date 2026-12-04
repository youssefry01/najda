package com.najda.backend.device.api;

/**
 * The answer to POST /api/devices/{id}/events.
 *
 * @param status     ACCEPTED (incident created), ALREADY_ACTIVE, CANCELLED, TEST_OK or RECORDED
 * @param incidentId the incident the event created, joined or cancelled; null when there is none
 * @param duplicate  true when this eventId was already processed: the original answer is returned, nothing is redone
 * @param serverTime server time in epoch seconds
 */
public record DeviceEventResponse(String status, String eventId, Long incidentId, boolean duplicate, long serverTime) {

    /** 202 for something newly accepted, 200 for everything else (a replay, a test, a join, a cancel). */
    public int httpStatus() {
        boolean fresh = !duplicate && (status.equals("ACCEPTED") || status.equals("RECORDED"));
        return fresh ? 202 : 200;
    }
}