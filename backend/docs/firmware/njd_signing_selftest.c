/*
 * Host self-test for njd_signing.h. Build and run it before flashing anything:
 *
 *     gcc -Wall -Wextra -O1 njd_signing_selftest.c -lmbedcrypto -o njd_signing_selftest && ./njd_signing_selftest
 *
 * Every expected value was produced by independent implementations (Python and Java) and is also checked by the
 * server's own unit tests, so a pass means the firmware and the server agree to the byte.
 *
 * "emit" mode prints the signature for a request given on the command line, for cross-checking:
 *     ./njd_signing_selftest emit <secret> <METHOD> <path> <timestamp> <nonce> <body>
 */
#include <stdlib.h>
#include "njd_signing.h"

static int failures = 0;

static void check(const char *name, const char *got, const char *expected) {
    int ok = strcmp(got, expected) == 0;
    printf("%s %s\n", ok ? "OK  " : "FAIL", name);
    if (!ok) {
        printf("     expected %s\n     got      %s\n", expected, got);
        failures++;
    }
}

static uint32_t state = 0x12345678u;
static uint32_t fake_random(void) {          /* deterministic xorshift, only for the self-test */
    state ^= state << 13;
    state ^= state >> 17;
    state ^= state << 5;
    return state;
}

int main(int argc, char **argv) {
    if (argc == 8 && strcmp(argv[1], "emit") == 0) {
        char sig[NJD_HEX_BUF];
        const uint8_t *body = (const uint8_t *)argv[7];
        if (njd_sign(argv[2], argv[3], argv[4], argv[5], argv[6], body, strlen(argv[7]), sig) != 0) return 2;
        puts(sig);
        return 0;
    }

    const char *secret = "06aba574e139dd7aab9f07b18fb97c1c11b8616f5df1f54ad6a50702a3fee608";
    const char *body =
        "{\"v\":1,\"eventId\":\"6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10\",\"type\":\"BUTTON\",\"category\":\"FIRE\","
        "\"triggeredAt\":1796000000,\"seq\":42,\"readings\":{\"tempC\":71.25,\"smoke\":612,\"flame\":true},"
        "\"battery\":94,\"rssi\":-61,\"fw\":\"0.3.1\"}";
    char out[NJD_HEX_BUF];

    njd_sha256_hex((const uint8_t *)body, strlen(body), out);
    check("body hash", out, "39457bb3ce33a3ca1515c80b2210d7ca0686db4421b7b6cfa5d62cbea177cc70");

    njd_sha256_hex(NULL, 0, out);
    check("empty body hash", out, "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");

    njd_sign(secret, "POST", "/api/devices/NJD-KIT-000001/events", "1796000000", "9f2c0b7e41a8d3c5",
             (const uint8_t *)body, strlen(body), out);
    check("POST signature", out, "717b631ab7d87a3818d768cc3fce309615e1b1103e6cc78802e6290c2f4603eb");

    njd_sign(secret, "GET", "/api/devices/NJD-KIT-000001/status", "1796000005", "a1b2c3d4e5f60718", NULL, 0, out);
    check("GET signature", out, "495f99655702f4de6b751511e0004380c54394607b44f629b987064c6337649f");

    /* A different body must give a different signature. */
    njd_sign(secret, "POST", "/api/devices/NJD-KIT-000001/events", "1796000000", "9f2c0b7e41a8d3c5",
             (const uint8_t *)"{}", 2, out);
    int differs = strcmp(out, "717b631ab7d87a3818d768cc3fce309615e1b1103e6cc78802e6290c2f4603eb") != 0;
    printf("%s tampered body changes the signature\n", differs ? "OK  " : "FAIL");
    if (!differs) failures++;

    /* Nonce and event id formats the server accepts. */
    char nonce[NJD_NONCE_BUF], event_id[NJD_EVENT_ID_BUF], second[NJD_EVENT_ID_BUF];
    njd_make_nonce(fake_random, nonce);
    int nonce_ok = strlen(nonce) == 16;
    for (size_t i = 0; i < strlen(nonce); i++) nonce_ok &= (nonce[i] >= '0' && nonce[i] <= '9') || (nonce[i] >= 'a' && nonce[i] <= 'f');
    printf("%s nonce is 16 lower-case hex characters (%s)\n", nonce_ok ? "OK  " : "FAIL", nonce);
    if (!nonce_ok) failures++;

    njd_make_event_id(fake_random, event_id);
    njd_make_event_id(fake_random, second);
    int uuid_ok = strlen(event_id) == 36 && event_id[8] == '-' && event_id[13] == '-' && event_id[18] == '-'
                  && event_id[23] == '-' && event_id[14] == '4' && strchr("89ab", event_id[19]) != NULL
                  && strcmp(event_id, second) != 0;
    printf("%s event id is a version-4 UUID and ids differ (%s)\n", uuid_ok ? "OK  " : "FAIL", event_id);
    if (!uuid_ok) failures++;

    printf(failures == 0 ? "\nall checks passed\n" : "\n%d CHECK(S) FAILED\n", failures);
    return failures == 0 ? 0 : 1;
}