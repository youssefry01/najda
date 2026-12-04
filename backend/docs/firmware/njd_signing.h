/*
 * Najda device protocol v1: request signing, event ids and nonces for the ESP32 (any mbedTLS target).
 *
 * Header-only. It uses only mbedtls/md.h (mbedtls_md and mbedtls_md_hmac), which exist in mbedTLS 2.x and 3.x, so it
 * builds with every Arduino-ESP32 and ESP-IDF release. It was compiled and run on a host against the test vectors in
 * docs/device-api.md and its output was accepted by the server's authenticator.
 *
 *   signature = hex( HMAC-SHA256( key = secret as 64 ASCII characters, msg = canonical ) )
 *   canonical = "v1\n" METHOD "\n" path "\n" timestamp "\n" nonce "\n" hex( SHA-256( body ) )
 *
 * Rules the firmware must keep (the server enforces all of them):
 *  - The secret is used as TEXT, exactly as issued. Do not hex-decode it.
 *  - The path is the request path only: no host, no query string.
 *  - The body hashed is the exact byte sequence sent. Build the JSON once, sign it, send the same buffer.
 *  - Every attempt, including a retry of the same event, needs a NEW timestamp and a NEW nonce.
 *    The event id stays the same on a retry: that is what makes it idempotent.
 */
#ifndef NJD_SIGNING_H
#define NJD_SIGNING_H

#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

#include "mbedtls/md.h"

#define NJD_HEX_BUF 65          /* 64 hex characters + terminator: a SHA-256 or HMAC-SHA256 digest as text */
#define NJD_NONCE_BUF 17        /* 16 hex characters + terminator */
#define NJD_EVENT_ID_BUF 37     /* UUID text "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" + terminator */
#define NJD_CANONICAL_MAX 384   /* "v1" + method + path + timestamp + nonce + body hash fit comfortably */

static void njd_to_hex(const uint8_t *in, size_t len, char *out) {
    static const char digits[] = "0123456789abcdef";
    for (size_t i = 0; i < len; i++) {
        out[i * 2] = digits[in[i] >> 4];
        out[i * 2 + 1] = digits[in[i] & 0x0F];
    }
    out[len * 2] = '\0';
}

/* hex(SHA-256(data)) into out. Returns 0 on success. */
static int njd_sha256_hex(const uint8_t *data, size_t len, char out[NJD_HEX_BUF]) {
    uint8_t digest[32];
    const mbedtls_md_info_t *info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if (info == NULL) return -1;
    if (mbedtls_md(info, data ? data : (const uint8_t *)"", len, digest) != 0) return -1;
    njd_to_hex(digest, sizeof digest, out);
    return 0;
}

/*
 * Signs one request. Returns 0 on success, negative on failure (-2: the canonical string did not fit).
 *   secret    the 64 characters issued at registration
 *   method    "GET" or "POST", upper case
 *   path      for example "/api/devices/NJD-KIT-000001/events"
 *   timestamp Unix epoch seconds as decimal text: the same text you send in X-Timestamp
 *   nonce     the same text you send in X-Nonce
 *   body      the exact request body (NULL and 0 for a GET)
 */
static int njd_sign(const char *secret, const char *method, const char *path, const char *timestamp,
                    const char *nonce, const uint8_t *body, size_t body_len, char out[NJD_HEX_BUF]) {
    char body_hash[NJD_HEX_BUF];
    if (njd_sha256_hex(body, body_len, body_hash) != 0) return -1;

    char canonical[NJD_CANONICAL_MAX];
    int n = snprintf(canonical, sizeof canonical, "v1\n%s\n%s\n%s\n%s\n%s", method, path, timestamp, nonce, body_hash);
    if (n < 0 || (size_t)n >= sizeof canonical) return -2;

    uint8_t mac[32];
    const mbedtls_md_info_t *info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if (info == NULL) return -1;
    if (mbedtls_md_hmac(info, (const uint8_t *)secret, strlen(secret), (const uint8_t *)canonical, (size_t)n, mac) != 0) {
        return -1;
    }
    njd_to_hex(mac, sizeof mac, out);
    return 0;
}

/*
 * A fresh nonce: 16 hex characters from two 32-bit random numbers. On the ESP32 pass esp_random (hardware RNG).
 * Never derive it from the clock alone: two requests in the same second must not share one.
 */
static void njd_make_nonce(uint32_t (*random32)(void), char out[NJD_NONCE_BUF]) {
    uint8_t raw[8];
    for (int i = 0; i < 2; i++) {
        uint32_t r = random32();
        raw[i * 4] = (uint8_t)(r >> 24);
        raw[i * 4 + 1] = (uint8_t)(r >> 16);
        raw[i * 4 + 2] = (uint8_t)(r >> 8);
        raw[i * 4 + 3] = (uint8_t)r;
    }
    njd_to_hex(raw, sizeof raw, out);
}

/*
 * A new event id as a version-4 UUID. Create it ONCE when the event happens, store it with the queued event, and
 * reuse it for every retry of that event.
 */
static void njd_make_event_id(uint32_t (*random32)(void), char out[NJD_EVENT_ID_BUF]) {
    uint8_t b[16];
    for (int i = 0; i < 4; i++) {
        uint32_t r = random32();
        b[i * 4] = (uint8_t)(r >> 24);
        b[i * 4 + 1] = (uint8_t)(r >> 16);
        b[i * 4 + 2] = (uint8_t)(r >> 8);
        b[i * 4 + 3] = (uint8_t)r;
    }
    b[6] = (uint8_t)((b[6] & 0x0F) | 0x40);   /* version 4 */
    b[8] = (uint8_t)((b[8] & 0x3F) | 0x80);   /* variant 10xx */
    snprintf(out, NJD_EVENT_ID_BUF, "%02x%02x%02x%02x-%02x%02x-%02x%02x-%02x%02x-%02x%02x%02x%02x%02x%02x",
             b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8], b[9], b[10], b[11], b[12], b[13], b[14], b[15]);
}

#endif /* NJD_SIGNING_H */