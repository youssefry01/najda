package com.najda.backend.device.api;

import java.time.Duration;

/**
 * An error of the device API. Carries the HTTP status and the machine-readable code the firmware reads. Codes are part
 * of the frozen v1 contract.
 */
public class DeviceApiException extends RuntimeException {

    private final int status;
    private final String code;
    private final Duration retryAfter;

    public DeviceApiException(int status, String code, String message) {
        this(status, code, message, null);
    }

    public DeviceApiException(int status, String code, String message, Duration retryAfter) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    public static DeviceApiException invalidPayload(String message) {
        return new DeviceApiException(400, "INVALID_PAYLOAD", message);
    }

    /** Rebuilds the error of an event that was rejected earlier, from the code stored with it. */
    public static DeviceApiException fromStoredCode(String code) {
        return switch (code == null ? "" : code) {
            case "CATEGORY_NOT_ALLOWED" -> new DeviceApiException(403, code,
                    "This device is not allowed to report that category.");
            case "EVENT_NOT_FOUND" -> new DeviceApiException(404, code,
                    "The event to cancel was not found for this device.");
            case "CANCEL_NOT_ALLOWED" -> new DeviceApiException(409, code,
                    "This incident can no longer be cancelled.");
            default -> new DeviceApiException(400, "INVALID_PAYLOAD", "The event was rejected.");
        };
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}