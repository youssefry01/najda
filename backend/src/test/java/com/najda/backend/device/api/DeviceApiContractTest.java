package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The status codes and error codes below are part of the frozen v1 contract: the firmware branches on them. */
class DeviceApiContractTest {

    @Test
    void aFreshAcceptedEventAnswers202() {
        assertEquals(202, new DeviceEventResponse("ACCEPTED", "e", 5L, false, 1L).httpStatus());
        assertEquals(202, new DeviceEventResponse("RECORDED", "e", null, false, 1L).httpStatus());
    }

    @Test
    void everythingElseAnswers200() {
        assertEquals(200, new DeviceEventResponse("ACCEPTED", "e", 5L, true, 1L).httpStatus());
        assertEquals(200, new DeviceEventResponse("RECORDED", "e", null, true, 1L).httpStatus());
        assertEquals(200, new DeviceEventResponse("ALREADY_ACTIVE", "e", 5L, false, 1L).httpStatus());
        assertEquals(200, new DeviceEventResponse("CANCELLED", "e", 5L, false, 1L).httpStatus());
        assertEquals(200, new DeviceEventResponse("TEST_OK", "e", null, false, 1L).httpStatus());
    }

    @Test
    void aRefusedEventIsRebuiltIntoTheSameErrorOnRetry() {
        DeviceApiException category = DeviceApiException.fromStoredCode("CATEGORY_NOT_ALLOWED");
        assertEquals(403, category.status());
        assertEquals("CATEGORY_NOT_ALLOWED", category.code());

        DeviceApiException missing = DeviceApiException.fromStoredCode("EVENT_NOT_FOUND");
        assertEquals(404, missing.status());
        assertEquals("EVENT_NOT_FOUND", missing.code());

        DeviceApiException cancel = DeviceApiException.fromStoredCode("CANCEL_NOT_ALLOWED");
        assertEquals(409, cancel.status());
        assertEquals("CANCEL_NOT_ALLOWED", cancel.code());
    }

    @Test
    void anUnknownStoredCodeBecomesAGenericBadRequestNeverAServerError() {
        for (String code : new String[] {null, "", "SOMETHING_NEW"}) {
            DeviceApiException error = DeviceApiException.fromStoredCode(code);
            assertEquals(400, error.status());
            assertEquals("INVALID_PAYLOAD", error.code());
        }
    }

    @Test
    void invalidPayloadIsA400WithItsOwnCode() {
        DeviceApiException error = DeviceApiException.invalidPayload("bad");
        assertEquals(400, error.status());
        assertEquals("INVALID_PAYLOAD", error.code());
        assertEquals("bad", error.getMessage());
        assertNull(error.retryAfter());
    }

    @Test
    void aRateLimitErrorCarriesTheRetryDelay() {
        DeviceApiException error = new DeviceApiException(429, "RATE_LIMITED", "slow down", Duration.ofSeconds(30));
        assertEquals(429, error.status());
        assertEquals(Duration.ofSeconds(30), error.retryAfter());
    }
}