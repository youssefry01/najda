package com.najda.backend.device.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * The expected values below were produced by a second, independent implementation (Python's hmac and hashlib), not by
 * this code. The firmware must produce the same bytes: these are the test vectors in the device API document.
 */
class DeviceSigningTest {

    private static final String MASTER = DeviceTestSupport.MASTER_KEY;
    private static final String DEVICE = "NJD-KIT-000001";

    private static final String SECRET_V1 = "06aba574e139dd7aab9f07b18fb97c1c11b8616f5df1f54ad6a50702a3fee608";
    private static final String SECRET_V2 = "60567d1fb033245a51438209a22570bcde99e3f6451b10350172564e7180a5ff";

    private static final String BODY = "{\"v\":1,\"eventId\":\"6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10\",\"type\":\"BUTTON\","
            + "\"category\":\"FIRE\",\"triggeredAt\":1796000000,\"seq\":42,"
            + "\"readings\":{\"tempC\":71.25,\"smoke\":612,\"flame\":true},\"battery\":94,\"rssi\":-61,\"fw\":\"0.3.1\"}";
    private static final String BODY_SHA256 = "39457bb3ce33a3ca1515c80b2210d7ca0686db4421b7b6cfa5d62cbea177cc70";
    private static final String EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    private static final String POST_PATH = "/api/devices/NJD-KIT-000001/events";
    private static final String POST_TIMESTAMP = "1796000000";
    private static final String POST_NONCE = "9f2c0b7e41a8d3c5";
    private static final String POST_SIGNATURE = "717b631ab7d87a3818d768cc3fce309615e1b1103e6cc78802e6290c2f4603eb";

    private static final String GET_PATH = "/api/devices/NJD-KIT-000001/status";
    private static final String GET_TIMESTAMP = "1796000005";
    private static final String GET_NONCE = "a1b2c3d4e5f60718";
    private static final String GET_SIGNATURE = "495f99655702f4de6b751511e0004380c54394607b44f629b987064c6337649f";

    private static byte[] body() {
        return BODY.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void derivesTheDeviceSecretFromMasterKeyIdAndVersion() {
        assertEquals(SECRET_V1, DeviceSigning.deriveSecret(MASTER, DEVICE, 1));
        assertEquals(SECRET_V2, DeviceSigning.deriveSecret(MASTER, DEVICE, 2));
        assertEquals(64, SECRET_V1.length());
    }

    @Test
    void differentDevicesGetDifferentSecrets() {
        assertNotEquals(SECRET_V1, DeviceSigning.deriveSecret(MASTER, "NJD-KIT-000002", 1));
    }

    @Test
    void hashesTheBodyLikeSha256() {
        assertEquals(BODY_SHA256, DeviceSigning.sha256Hex(body()));
        assertEquals(EMPTY_SHA256, DeviceSigning.sha256Hex(new byte[0]));
    }

    @Test
    void buildsTheCanonicalString() {
        assertEquals("v1\nPOST\n" + POST_PATH + "\n" + POST_TIMESTAMP + "\n" + POST_NONCE + "\n" + BODY_SHA256,
                DeviceSigning.canonicalString("POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body()));
    }

    @Test
    void methodIsUpperCasedInTheCanonicalString() {
        assertEquals(DeviceSigning.canonicalString("POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body()),
                DeviceSigning.canonicalString("post", POST_PATH, POST_TIMESTAMP, POST_NONCE, body()));
    }

    @Test
    void signsAPostWithABody() {
        assertEquals(POST_SIGNATURE,
                DeviceSigning.sign(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body()));
    }

    @Test
    void signsAGetWithAnEmptyBody() {
        assertEquals(GET_SIGNATURE,
                DeviceSigning.sign(SECRET_V1, "GET", GET_PATH, GET_TIMESTAMP, GET_NONCE, new byte[0]));
    }

    @Test
    void verifiesAGenuineSignature() {
        assertTrue(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(), POST_SIGNATURE));
        assertTrue(DeviceSigning.verify(SECRET_V1, "GET", GET_PATH, GET_TIMESTAMP, GET_NONCE, new byte[0], GET_SIGNATURE));
    }

    @Test
    void acceptsTheSignatureInUpperCaseHex() {
        assertTrue(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(),
                POST_SIGNATURE.toUpperCase()));
    }

    @Test
    void rejectsAnyChangeToTheSignedParts() {
        byte[] tampered = BODY.replace("FIRE", "MEDI").getBytes(StandardCharsets.UTF_8);
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, tampered, POST_SIGNATURE));
        assertFalse(DeviceSigning.verify(SECRET_V1, "PUT", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(), POST_SIGNATURE));
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", "/api/devices/NJD-KIT-000001/heartbeat", POST_TIMESTAMP,
                POST_NONCE, body(), POST_SIGNATURE));
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, "1796000001", POST_NONCE, body(), POST_SIGNATURE));
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, "0000000000000000", body(), POST_SIGNATURE));
        assertFalse(DeviceSigning.verify(SECRET_V2, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(), POST_SIGNATURE));
    }

    @Test
    void rejectsMissingOrMalformedSignatures() {
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(), null));
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(), ""));
        assertFalse(DeviceSigning.verify(SECRET_V1, "POST", POST_PATH, POST_TIMESTAMP, POST_NONCE, body(),
                POST_SIGNATURE.substring(0, 63)));
    }
}