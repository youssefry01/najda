package com.najda.backend.device.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The cryptography of the device protocol, v1. Pure JDK, no framework: the firmware implements exactly the same two
 * steps (mbedtls on the ESP32), and the test vectors in DeviceSigningTest pin both sides to the same bytes.
 *
 * <pre>
 *   secret    = hex( HMAC-SHA256( key = masterKey (UTF-8), msg = "njd-device-v1|" + publicId + "|" + keyVersion ) )
 *   canonical = "v1\n" + METHOD + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + hex( SHA-256( body ) )
 *   signature = hex( HMAC-SHA256( key = secret (its 64 ASCII characters, as issued), msg = canonical ) )
 * </pre>
 *
 * All hex is lower case. {@code timestamp} and {@code nonce} are the header values exactly as sent. The path is the
 * request path without any query string (v1 has none). The body is the raw request bytes (empty for GET).
 */
public final class DeviceSigning {

    public static final String PROTOCOL = "v1";
    private static final String KEY_CONTEXT = "njd-device-v1";

    private DeviceSigning() {}

    /** The 64-character secret issued to one device. Never stored: derived again whenever it is needed. */
    public static String deriveSecret(String masterKey, String publicId, int keyVersion) {
        return hmacHex(masterKey.getBytes(StandardCharsets.UTF_8), KEY_CONTEXT + "|" + publicId + "|" + keyVersion);
    }

    public static String canonicalString(String method, String path, String timestamp, String nonce, byte[] body) {
        return PROTOCOL + "\n" + method.toUpperCase(Locale.ROOT) + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n"
                + sha256Hex(body);
    }

    public static String sign(String secret, String method, String path, String timestamp, String nonce, byte[] body) {
        return hmacHex(secret.getBytes(StandardCharsets.UTF_8), canonicalString(method, path, timestamp, nonce, body));
    }

    /** Constant-time comparison; the signature may be given in upper or lower case. */
    public static boolean verify(String secret, String method, String path, String timestamp, String nonce,
                                 byte[] body, String signatureHex) {
        if (signatureHex == null) {
            return false;
        }
        byte[] expected = sign(secret, method, path, timestamp, nonce, body).getBytes(StandardCharsets.US_ASCII);
        byte[] given = signatureHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, given);
    }

    public static String sha256Hex(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static String hmacHex(byte[] key, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return toHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    private static String toHex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[i * 2] = digits[(bytes[i] >> 4) & 0xF];
            out[i * 2 + 1] = digits[bytes[i] & 0xF];
        }
        return new String(out);
    }
}