package com.najda.backend.device.security;

/** The result of authenticating one device request. */
public sealed interface AuthOutcome permits AuthOutcome.Accepted, AuthOutcome.Rejected {

    /** The request is genuine and fresh. */
    record Accepted(DeviceCredentials device) implements AuthOutcome {}

    /**
     * The request was refused.
     *
     * @param status   HTTP status to answer with
     * @param code     machine-readable code the firmware reads (BAD_SIGNATURE, CLOCK_SKEW, DEVICE_DISABLED...)
     * @param message  short human-readable text
     * @param reason   the precise internal reason: logged, and only sent to the device when verbose errors are on
     * @param deviceId the device id taken from the path, if it had the right shape (safe to log), else null
     */
    record Rejected(int status, String code, String message, String reason, String deviceId) implements AuthOutcome {}
}