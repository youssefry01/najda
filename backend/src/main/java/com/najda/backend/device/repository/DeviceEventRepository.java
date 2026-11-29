package com.najda.backend.device.repository;

import com.najda.backend.device.model.DeviceEvent;
import com.najda.backend.device.model.DeviceEventOutcome;
import com.najda.backend.device.model.DeviceEventType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceEventRepository extends JpaRepository<DeviceEvent, Long> {

    /** The stored result of an event this device already sent (idempotent retry). */
    Optional<DeviceEvent> findByDeviceIdAndEventId(Long deviceId, String eventId);

    List<DeviceEvent> findTop50ByDeviceIdOrderByReceivedAtDesc(Long deviceId);

    /**
     * True if an alert of this type was already reported to people since {@code since}. Alerts that were suppressed
     * carry a detail and are ignored here, so a device that keeps repeating an alert cannot extend the quiet period.
     */
    boolean existsByDeviceIdAndEventTypeAndOutcomeAndDetailIsNullAndReceivedAtAfter(
            Long deviceId, DeviceEventType eventType, DeviceEventOutcome outcome, Instant since);
}