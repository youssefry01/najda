package com.najda.backend.device.security;

import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.model.DeviceStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether a request to /api/devices/** comes from a registered device and is fresh. No servlet, no Spring:
 * the servlet filter is a thin adapter around this class, and every rule below is covered by plain unit tests.
 *
 * Order matters. The signature is checked BEFORE anything is revealed: an unknown device, a bad key version and a wrong
 * signature all look identical to the caller. Only a correctly signed request learns that its clock is off or that its
 * device is disabled. Details go to the log, and to the caller only when verbose errors are switched on.
 */
public class DeviceRequestAuthenticator {

    private static final Pattern DEVICE_PATH = Pattern.compile("^/api/devices/([A-Za-z0-9-]{1,32})(/.*)?$");
    private static final Pattern KEY_VERSION = Pattern.compile("^[0-9]{1,4}$");
    private static final Pattern TIMESTAMP = Pattern.compile("^[0-9]{1,12}$");
    private static final Pattern NONCE = Pattern.compile("^[A-Za-z0-9_-]{16,64}$");
    private static final Pattern SIGNATURE = Pattern.compile("^[0-9a-fA-F]{64}$");

    private final DeviceProperties properties;
    private final DeviceDirectory directory;
    private final DeviceKeyService keys;
    private final NonceRegistry nonces;
    private final Clock clock;

    public DeviceRequestAuthenticator(DeviceProperties properties, DeviceDirectory directory, DeviceKeyService keys,
                                      NonceRegistry nonces, Clock clock) {
        if (properties.nonceTtl().compareTo(properties.clockSkew().multipliedBy(2)) <= 0) {
            throw new IllegalStateException("najda.device.nonce-ttl must be longer than twice najda.device.clock-skew");
        }
        this.properties = properties;
        this.directory = directory;
        this.keys = keys;
        this.nonces = nonces;
        this.clock = clock;
    }

    public AuthOutcome authenticate(SignedRequest request) {
        if (!keys.isConfigured()) {
            return new AuthOutcome.Rejected(503, "DEVICE_AUTH_NOT_CONFIGURED",
                    "Device authentication is not configured on this server.", "MASTER_KEY_MISSING", null);
        }

        Matcher path = request.path() == null ? null : DEVICE_PATH.matcher(request.path());
        if (path == null || !path.matches()) {
            return deny("PATH_NOT_A_DEVICE_PATH", null);
        }
        String pathDeviceId = path.group(1);

        if (!pathDeviceId.equals(request.deviceIdHeader())) {
            return deny("DEVICE_ID_HEADER_MISMATCH", pathDeviceId);
        }
        if (!matches(KEY_VERSION, request.keyVersionHeader())) {
            return deny("BAD_KEY_VERSION_HEADER", pathDeviceId);
        }
        int keyVersion = Integer.parseInt(request.keyVersionHeader());
        if (keyVersion < 1) {
            return deny("BAD_KEY_VERSION_HEADER", pathDeviceId);
        }
        if (!matches(TIMESTAMP, request.timestampHeader())) {
            return deny("BAD_TIMESTAMP_HEADER", pathDeviceId);
        }
        if (!matches(NONCE, request.nonceHeader())) {
            return deny("BAD_NONCE_HEADER", pathDeviceId);
        }
        if (!matches(SIGNATURE, request.signatureHeader())) {
            return deny("BAD_SIGNATURE_HEADER", pathDeviceId);
        }

        byte[] body = request.body() == null ? new byte[0] : request.body();
        if (body.length > properties.maxBodyBytes()) {
            return new AuthOutcome.Rejected(400, "INVALID_PAYLOAD", "The request body is too large.",
                    "PAYLOAD_TOO_LARGE", pathDeviceId);
        }

        Instant now = clock.instant();

        Optional<DeviceCredentials> found = directory.find(pathDeviceId);
        if (found.isEmpty()) {
            return deny("UNKNOWN_DEVICE", pathDeviceId);
        }
        DeviceCredentials device = found.get();

        Optional<String> secret = keys.secretForRequest(device, keyVersion, now);
        if (secret.isEmpty()) {
            return deny("KEY_VERSION_NOT_ACCEPTED", pathDeviceId);
        }

        boolean genuine = DeviceSigning.verify(secret.get(), request.method(), request.path(),
                request.timestampHeader(), request.nonceHeader(), body, request.signatureHeader());
        if (!genuine) {
            return deny("SIGNATURE_MISMATCH", pathDeviceId);
        }

        // From here on the caller proved it holds the device secret, so it may be told what is wrong.
        long sentAt = Long.parseLong(request.timestampHeader());
        long skew = Math.abs(now.getEpochSecond() - sentAt);
        if (skew > properties.clockSkew().toSeconds()) {
            return new AuthOutcome.Rejected(401, "CLOCK_SKEW",
                    "The device clock differs from server time. Resynchronise the clock and retry.",
                    "CLOCK_SKEW_" + skew + "S", pathDeviceId);
        }

        if (!nonces.register(device.id(), request.nonceHeader(), now.plus(properties.nonceTtl()))) {
            return deny("REPLAYED_NONCE", pathDeviceId);
        }

        if (device.status() == DeviceStatus.DISABLED || device.status() == DeviceStatus.RETIRED) {
            return new AuthOutcome.Rejected(403, "DEVICE_DISABLED", "This device is disabled.",
                    "DEVICE_" + device.status(), pathDeviceId);
        }

        return new AuthOutcome.Accepted(device);
    }

    private static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value).matches();
    }

    private static AuthOutcome deny(String reason, String deviceId) {
        return new AuthOutcome.Rejected(401, "BAD_SIGNATURE", "Request signature rejected.", reason, deviceId);
    }
}