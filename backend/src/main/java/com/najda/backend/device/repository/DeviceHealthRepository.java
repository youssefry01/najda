package com.najda.backend.device.repository;

import com.najda.backend.device.model.DeviceHealth;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceHealthRepository extends JpaRepository<DeviceHealth, Long> {

    /** Commissioned devices that were online but have not been heard from since {@code cutoff}. */
    @Query("""
        SELECT h FROM DeviceHealth h
        WHERE h.online = true AND h.lastSeenAt < :cutoff
        AND EXISTS (SELECT d.id FROM Device d
                    WHERE d.id = h.deviceId AND d.status = com.najda.backend.device.model.DeviceStatus.ACTIVE)
        """)
    List<DeviceHealth> findActiveSilentSince(@Param("cutoff") Instant cutoff);
}