package com.najda.backend.device.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.model.DeviceStatus;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeviceRequestAuthenticatorTest {

    private static final long NOW = 1796000000L;
    private static final String ID = "NJD-KIT-000001";
    private static final String PATH = "/api/devices/" + ID + "/events";
    private static final String NONCE = "9f2c0b7e41a8d3c5";
    private static final byte[] BODY = "{\"v\":1,\"eventId\":\"6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10\",\"type\":\"TEST\"}"
            .getBytes(StandardCharsets.UTF_8);

    private final Clock clock = Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC);
    private final Map<String, DeviceCredentials> devices = new HashMap<>();
    private final Set<String> usedNonces = new HashSet<>();

    private DeviceRequestAuthenticator authenticator() {
        return authenticator(DeviceTestSupport.properties());
    }

    private DeviceRequestAuthenticator authenticator(DeviceProperties properties) {
        DeviceDirectory directory = publicId -> Optional.ofNullable(devices.get(publicId));
        NonceRegistry nonces = (deviceId, nonce, expiresAt) -> usedNonces.add(deviceId + ":" + nonce);
        return new DeviceRequestAuthenticator(properties, directory, new DeviceKeyService(properties), nonces, clock);
    }

    private DeviceCredentials register(DeviceStatus status, int keyVersion, Instant previousValidUntil) {
        DeviceCredentials device = new DeviceCredentials(7L, ID, status, keyVersion, previousValidUntil);
        devices.put(ID, device);
        return device;
    }

    private static String secret(int version) {
        return DeviceSigning.deriveSecret(DeviceTestSupport.MASTER_KEY, ID, version);
    }

    /** A request exactly as the firmware would build it. */
    private static SignedRequest signed(String secret, int keyVersion, long timestamp, String nonce, byte[] body) {
        String ts = Long.toString(timestamp);
        String signature = DeviceSigning.sign(secret, "POST", PATH, ts, nonce, body);
        return new SignedRequest("POST", PATH, ID, Integer.toString(keyVersion), ts, nonce, signature, body);
    }

    private static AuthOutcome.Rejected rejected(AuthOutcome outcome) {
        assertTrue(outcome instanceof AuthOutcome.Rejected, "expected a rejection but got " + outcome);
        return (AuthOutcome.Rejected) outcome;
    }

    @Test
    void acceptsAGenuineFreshRequest() {
        register(DeviceStatus.ACTIVE, 1, null);
        AuthOutcome outcome = authenticator().authenticate(signed(secret(1), 1, NOW, NONCE, BODY));
        assertTrue(outcome instanceof AuthOutcome.Accepted);
        assertEquals(7L, ((AuthOutcome.Accepted) outcome).device().id());
    }

    @Test
    void acceptsADeviceThatIsNotCommissionedYet() {
        register(DeviceStatus.PROVISIONED, 1, null);
        assertTrue(authenticator().authenticate(signed(secret(1), 1, NOW, NONCE, BODY)) instanceof AuthOutcome.Accepted);
    }

    @Test
    void rejectsAWrongSignature() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest good = signed(secret(1), 1, NOW, NONCE, BODY);
        SignedRequest bad = new SignedRequest(good.method(), good.path(), good.deviceIdHeader(), good.keyVersionHeader(),
                good.timestampHeader(), good.nonceHeader(), "0".repeat(64), good.body());
        AuthOutcome.Rejected result = rejected(authenticator().authenticate(bad));
        assertEquals(401, result.status());
        assertEquals("BAD_SIGNATURE", result.code());
        assertEquals("SIGNATURE_MISMATCH", result.reason());
    }

    @Test
    void rejectsABodyThatWasChangedAfterSigning() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest good = signed(secret(1), 1, NOW, NONCE, BODY);
        byte[] other = "{\"v\":1,\"type\":\"BUTTON\"}".getBytes(StandardCharsets.UTF_8);
        SignedRequest tampered = new SignedRequest(good.method(), good.path(), good.deviceIdHeader(),
                good.keyVersionHeader(), good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), other);
        assertEquals("SIGNATURE_MISMATCH", rejected(authenticator().authenticate(tampered)).reason());
    }

    @Test
    void anUnknownDeviceLooksExactlyLikeABadSignature() {
        AuthOutcome.Rejected unknown = rejected(authenticator().authenticate(signed(secret(1), 1, NOW, NONCE, BODY)));
        assertEquals(401, unknown.status());
        assertEquals("BAD_SIGNATURE", unknown.code());
        assertEquals("Request signature rejected.", unknown.message());
        assertEquals("UNKNOWN_DEVICE", unknown.reason());
    }

    @Test
    void aKeyVersionThatIsNotAcceptedLooksLikeABadSignature() {
        register(DeviceStatus.ACTIVE, 1, null);
        AuthOutcome.Rejected result = rejected(authenticator().authenticate(signed(secret(2), 2, NOW, NONCE, BODY)));
        assertEquals("BAD_SIGNATURE", result.code());
        assertEquals("KEY_VERSION_NOT_ACCEPTED", result.reason());
    }

    @Test
    void rejectsADeviceIdHeaderThatDiffersFromThePath() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest good = signed(secret(1), 1, NOW, NONCE, BODY);
        SignedRequest wrong = new SignedRequest(good.method(), good.path(), "NJD-KIT-000002", good.keyVersionHeader(),
                good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), good.body());
        assertEquals("DEVICE_ID_HEADER_MISMATCH", rejected(authenticator().authenticate(wrong)).reason());
    }

    @Test
    void rejectsEveryMissingOrMalformedHeader() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest good = signed(secret(1), 1, NOW, NONCE, BODY);
        DeviceRequestAuthenticator auth = authenticator();

        SignedRequest[] broken = {
            new SignedRequest(good.method(), good.path(), null, good.keyVersionHeader(), good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, null, good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "0", good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "abc", good.timestampHeader(), good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", null, good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", "12x", good.nonceHeader(), good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", good.timestampHeader(), null, good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", good.timestampHeader(), "short", good.signatureHeader(), good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", good.timestampHeader(), good.nonceHeader(), null, good.body()),
            new SignedRequest(good.method(), good.path(), ID, "1", good.timestampHeader(), good.nonceHeader(), "not-hex", good.body()),
        };
        for (SignedRequest request : broken) {
            AuthOutcome.Rejected result = rejected(auth.authenticate(request));
            assertEquals(401, result.status());
            assertEquals("BAD_SIGNATURE", result.code());
        }
    }

    @Test
    void rejectsAPathOutsideTheDeviceApi() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest request = new SignedRequest("POST", "/api/incidents", ID, "1", Long.toString(NOW), NONCE,
                "0".repeat(64), BODY);
        assertEquals("PATH_NOT_A_DEVICE_PATH", rejected(authenticator().authenticate(request)).reason());
    }

    @Test
    void aStaleClockIsReportedOnlyToACorrectlySignedRequest() {
        register(DeviceStatus.ACTIVE, 1, null);
        long stale = NOW - 3600;

        AuthOutcome.Rejected genuine = rejected(authenticator().authenticate(signed(secret(1), 1, stale, NONCE, BODY)));
        assertEquals(401, genuine.status());
        assertEquals("CLOCK_SKEW", genuine.code());

        AuthOutcome.Rejected forged = rejected(authenticator().authenticate(signed("f".repeat(64), 1, stale, "aaaaaaaaaaaaaaaa", BODY)));
        assertEquals("BAD_SIGNATURE", forged.code());
    }

    @Test
    void theClockWindowIsInclusiveOfTheLimit() {
        register(DeviceStatus.ACTIVE, 1, null);
        assertTrue(authenticator().authenticate(signed(secret(1), 1, NOW - 120, "aaaaaaaaaaaaaaa1", BODY)) instanceof AuthOutcome.Accepted);
        assertTrue(authenticator().authenticate(signed(secret(1), 1, NOW + 120, "aaaaaaaaaaaaaaa2", BODY)) instanceof AuthOutcome.Accepted);
        assertEquals("CLOCK_SKEW", rejected(authenticator().authenticate(signed(secret(1), 1, NOW - 121, "aaaaaaaaaaaaaaa3", BODY))).code());
        assertEquals("CLOCK_SKEW", rejected(authenticator().authenticate(signed(secret(1), 1, NOW + 121, "aaaaaaaaaaaaaaa4", BODY))).code());
    }

    @Test
    void aRequestCanBeUsedOnlyOnce() {
        register(DeviceStatus.ACTIVE, 1, null);
        SignedRequest request = signed(secret(1), 1, NOW, NONCE, BODY);
        DeviceRequestAuthenticator auth = authenticator();
        assertTrue(auth.authenticate(request) instanceof AuthOutcome.Accepted);

        AuthOutcome.Rejected replay = rejected(auth.authenticate(request));
        assertEquals("BAD_SIGNATURE", replay.code());
        assertEquals("REPLAYED_NONCE", replay.reason());
    }

    @Test
    void aRetryWithAFreshNonceIsAcceptedEvenForTheSameEvent() {
        register(DeviceStatus.ACTIVE, 1, null);
        DeviceRequestAuthenticator auth = authenticator();
        assertTrue(auth.authenticate(signed(secret(1), 1, NOW, "aaaaaaaaaaaaaaa1", BODY)) instanceof AuthOutcome.Accepted);
        assertTrue(auth.authenticate(signed(secret(1), 1, NOW, "aaaaaaaaaaaaaaa2", BODY)) instanceof AuthOutcome.Accepted);
    }

    @Test
    void aFailedSignatureDoesNotUseUpTheNonce() {
        register(DeviceStatus.ACTIVE, 1, null);
        DeviceRequestAuthenticator auth = authenticator();
        assertEquals("BAD_SIGNATURE", rejected(auth.authenticate(signed("f".repeat(64), 1, NOW, NONCE, BODY))).code());
        assertTrue(auth.authenticate(signed(secret(1), 1, NOW, NONCE, BODY)) instanceof AuthOutcome.Accepted);
    }

    @Test
    void aDisabledDeviceIsToldSoOnlyAfterProvingItsIdentity() {
        register(DeviceStatus.DISABLED, 1, null);
        AuthOutcome.Rejected genuine = rejected(authenticator().authenticate(signed(secret(1), 1, NOW, NONCE, BODY)));
        assertEquals(403, genuine.status());
        assertEquals("DEVICE_DISABLED", genuine.code());

        AuthOutcome.Rejected forged = rejected(authenticator().authenticate(signed("f".repeat(64), 1, NOW, "aaaaaaaaaaaaaaaa", BODY)));
        assertEquals(401, forged.status());
        assertEquals("BAD_SIGNATURE", forged.code());
    }

    @Test
    void aRetiredDeviceIsRefusedToo() {
        register(DeviceStatus.RETIRED, 1, null);
        assertEquals("DEVICE_DISABLED", rejected(authenticator().authenticate(signed(secret(1), 1, NOW, NONCE, BODY))).code());
    }

    @Test
    void theOldKeyWorksDuringTheRotationGraceAndNotAfter() {
        register(DeviceStatus.ACTIVE, 2, Instant.ofEpochSecond(NOW + 3600));
        assertTrue(authenticator().authenticate(signed(secret(1), 1, NOW, "aaaaaaaaaaaaaaa1", BODY)) instanceof AuthOutcome.Accepted);
        assertTrue(authenticator().authenticate(signed(secret(2), 2, NOW, "aaaaaaaaaaaaaaa2", BODY)) instanceof AuthOutcome.Accepted);

        register(DeviceStatus.ACTIVE, 2, Instant.ofEpochSecond(NOW - 1));
        assertEquals("KEY_VERSION_NOT_ACCEPTED",
                rejected(authenticator().authenticate(signed(secret(1), 1, NOW, "aaaaaaaaaaaaaaa3", BODY))).reason());
    }

    @Test
    void rejectsABodyLargerThanTheLimit() {
        register(DeviceStatus.ACTIVE, 1, null);
        DeviceProperties small = DeviceTestSupport.properties(DeviceTestSupport.MASTER_KEY, Duration.ofSeconds(120),
                Duration.ofMinutes(5), 16);
        AuthOutcome.Rejected result = rejected(authenticator(small).authenticate(signed(secret(1), 1, NOW, NONCE, BODY)));
        assertEquals(400, result.status());
        assertEquals("INVALID_PAYLOAD", result.code());
    }

    @Test
    void answers503WhileTheMasterKeyIsMissing() {
        register(DeviceStatus.ACTIVE, 1, null);
        DeviceProperties none = DeviceTestSupport.properties("", Duration.ofSeconds(120), Duration.ofMinutes(5), 8192);
        AuthOutcome.Rejected result = rejected(authenticator(none).authenticate(signed(secret(1), 1, NOW, NONCE, BODY)));
        assertEquals(503, result.status());
        assertEquals("DEVICE_AUTH_NOT_CONFIGURED", result.code());
    }

    @Test
    void theNonceMemoryMustOutlastTheClockWindow() {
        DeviceProperties bad = DeviceTestSupport.properties(DeviceTestSupport.MASTER_KEY, Duration.ofSeconds(120),
                Duration.ofSeconds(240), 8192);
        assertThrows(IllegalStateException.class, () -> authenticator(bad));
    }
}