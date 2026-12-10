package com.najda.backend.device.security;

import java.time.Instant;

/** Remembers the nonces already used, so a captured request can never be replayed. */
@FunctionalInterface
public interface NonceRegistry {

    /** @return true if the nonce was new (now remembered until {@code expiresAt}); false if it was already used. */
    boolean register(long deviceId, String nonce, Instant expiresAt);
}