package com.najda.backend.device.service;

import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.model.Device;
import com.najda.backend.device.model.DeviceHealth;
import com.najda.backend.device.repository.DeviceHealthRepository;
import com.najda.backend.device.repository.DeviceRepository;
import com.najda.backend.notification.service.NotificationPublisher;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notices commissioned devices that stopped reporting. A device is marked offline once, after najda.device.offline-after
 * of silence, and the person responsible plus the admins are told once. When the device speaks again,
 * {@link DeviceHeartbeatService} marks it online and sends the "back online" notice.
 */
@Component
public class DeviceOfflineMonitor {

    private static final Logger log = LoggerFactory.getLogger(DeviceOfflineMonitor.class);

    private final DeviceHealthRepository healthRepository;
    private final DeviceRepository devices;
    private final NotificationPublisher notifications;
    private final DeviceProperties properties;
    private final Clock clock;

    public DeviceOfflineMonitor(DeviceHealthRepository healthRepository, DeviceRepository devices,
                                NotificationPublisher notifications, DeviceProperties properties, Clock clock) {
        this.healthRepository = healthRepository;
        this.devices = devices;
        this.notifications = notifications;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void markSilentDevicesOffline() {
        Instant cutoff = clock.instant().minus(properties.offlineAfter());
        List<DeviceHealth> silent = healthRepository.findActiveSilentSince(cutoff);
        for (DeviceHealth health : silent) {
            Device device = devices.findById(health.getDeviceId()).orElse(null);
            if (device == null) {
                continue;
            }
            health.setOnline(false);
            health.setOfflineNotified(true);
            healthRepository.save(health);
            notifications.deviceOffline(device.getId(), device.getResponsibleUser().getId(), device.displayLabel());
            log.info("Device {} marked offline (silent since {})", device.getPublicId(), health.getLastSeenAt());
        }
    }
}