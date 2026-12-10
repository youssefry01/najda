package com.najda.backend.device.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remembers used nonces in the database, so replay protection holds across restarts and across several server
 * instances. The primary key (device_id, nonce) makes "was it already used?" a single atomic insert.
 */
@Component
public class DeviceNonceStore implements NonceRegistry {

    private static final Logger log = LoggerFactory.getLogger(DeviceNonceStore.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final Clock clock;

    public DeviceNonceStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    @Transactional
    public boolean register(long deviceId, String nonce, Instant expiresAt) {
        int inserted = entityManager.createNativeQuery(
                        "INSERT INTO device_request_nonces (device_id, nonce, expires_at) "
                                + "VALUES (:deviceId, :nonce, :expiresAt) ON CONFLICT DO NOTHING")
                .setParameter("deviceId", deviceId)
                .setParameter("nonce", nonce)
                .setParameter("expiresAt", expiresAt)
                .executeUpdate();
        return inserted == 1;
    }

    /** A nonce only matters while its request could still pass the clock check, so expired ones are dropped. */
    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void purgeExpired() {
        int removed = entityManager.createNativeQuery("DELETE FROM device_request_nonces WHERE expires_at < :now")
                .setParameter("now", clock.instant())
                .executeUpdate();
        if (removed > 0) {
            log.debug("Removed {} expired device nonces", removed);
        }
    }
}