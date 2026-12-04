package com.najda.backend.device.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The latest thing a device told us about itself. One row per device, rewritten by every heartbeat. */
@Entity
@Table(name = "device_health")
@Getter
@Setter
@NoArgsConstructor
public class DeviceHealth {

    @Id
    @Column(name = "device_id")
    private Long deviceId;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(nullable = false)
    private boolean online = true;

    /** True once the "device offline" alert went out, so it is sent once per outage and not every minute. */
    @Column(name = "offline_notified", nullable = false)
    private boolean offlineNotified = false;

    @Column(name = "firmware_version", length = 40)
    private String firmwareVersion;

    @Column(name = "battery_percent")
    private Integer batteryPercent;

    @Column
    private Integer rssi;

    @Column(name = "uptime_seconds")
    private Long uptimeSeconds;

    @Column(nullable = false)
    private boolean tamper = false;

    /** Comma-separated fault codes the device currently reports (PROBE, PANEL, SMOKE...). Empty = healthy. */
    @Column(nullable = false, length = 200)
    private String faults = "";

    /** Last sensor readings as a JSON object. */
    @Column(columnDefinition = "TEXT")
    private String readings;

    /** How many events the unit still holds because it could not reach the server. */
    @Column(name = "queue_depth")
    private Integer queueDepth;

    /** The config version the unit says it is running. */
    @Column(name = "config_version")
    private Integer configVersion;

    public DeviceHealth(Long deviceId) {
        this.deviceId = deviceId;
    }
}