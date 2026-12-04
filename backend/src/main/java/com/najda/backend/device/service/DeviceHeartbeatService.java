package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceApiException;
import com.najda.backend.device.api.DevicePayloadParser;
import com.najda.backend.device.api.HeartbeatRequest;
import com.najda.backend.device.api.HeartbeatResponse;
import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.model.Device;
import com.najda.backend.device.model.DeviceHealth;
import com.najda.backend.device.repository.DeviceHealthRepository;
import com.najda.backend.device.repository.DeviceRepository;
import com.najda.backend.notification.service.NotificationPublisher;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records that a device is alive, and what it says about itself. */
@Service
public class DeviceHeartbeatService {

    private final DeviceRepository devices;
    private final DeviceHealthRepository healthRepository;
    private final DeviceConfigService configs;
    private final NotificationPublisher notifications;
    private final DeviceRateGuard rateGuard;
    private final DeviceProperties properties;
    private final Clock clock;

    public DeviceHeartbeatService(DeviceRepository devices, DeviceHealthRepository healthRepository,
                                  DeviceConfigService configs, NotificationPublisher notifications,
                                  DeviceRateGuard rateGuard, DeviceProperties properties, Clock clock) {
        this.devices = devices;
        this.healthRepository = healthRepository;
        this.configs = configs;
        this.notifications = notifications;
        this.rateGuard = rateGuard;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public HeartbeatResponse heartbeat(Long deviceId, byte[] body) {
        rateGuard.check("heartbeat", deviceId, properties.maxHeartbeatsPerMinute());
        HeartbeatRequest heartbeat = DevicePayloadParser.parseHeartbeat(body);

        Device device = devices.findById(deviceId)
                .orElseThrow(() -> new DeviceApiException(401, "BAD_SIGNATURE", "Request signature rejected."));
        DeviceHealth health = healthRepository.findById(deviceId).orElseGet(() -> new DeviceHealth(deviceId));
        markAlive(device, health);

        if (heartbeat.firmware() != null) {
            health.setFirmwareVersion(heartbeat.firmware());
        }
        health.setBatteryPercent(heartbeat.battery());
        health.setRssi(heartbeat.rssi());
        health.setUptimeSeconds(heartbeat.uptimeSeconds());
        health.setTamper(heartbeat.tamper());
        health.setFaults(String.join(",", heartbeat.faults()));
        health.setReadings(DevicePayloadParser.readingsJson(heartbeat.readings()));
        health.setQueueDepth(heartbeat.queueDepth());
        health.setConfigVersion(heartbeat.configVersion());
        healthRepository.save(health);

        return new HeartbeatResponse(clock.instant().getEpochSecond(), device.getStatus().name(), configs.forDevice(device));
    }

    /** Any authenticated event proves the device is alive too: refresh "last seen" without touching its readings. */
    public void markSeen(Device device, Integer battery, Integer rssi, String firmware) {
        DeviceHealth health = healthRepository.findById(device.getId())
                .orElseGet(() -> new DeviceHealth(device.getId()));
        markAlive(device, health);
        if (battery != null) {
            health.setBatteryPercent(battery);
        }
        if (rssi != null) {
            health.setRssi(rssi);
        }
        if (firmware != null) {
            health.setFirmwareVersion(firmware);
        }
        healthRepository.save(health);
    }

    private void markAlive(Device device, DeviceHealth health) {
        boolean wasReportedOffline = !health.isOnline() && health.isOfflineNotified();
        health.setLastSeenAt(clock.instant());
        health.setOnline(true);
        health.setOfflineNotified(false);
        if (wasReportedOffline) {
            notifications.deviceBackOnline(device.getId(), device.getResponsibleUser().getId(), device.displayLabel());
        }
    }
}