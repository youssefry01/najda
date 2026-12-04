package com.najda.backend.device.model;

import com.najda.backend.incident.model.IncidentCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One event received from a device (heartbeats are not stored here). (deviceId, eventId) is unique: that is the
 * idempotency key, so a retried event is answered from this row and never processed twice.
 */
@Entity
@Table(name = "device_events")
@Getter
@Setter
@NoArgsConstructor
public class DeviceEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false, updatable = false)
    private Long deviceId;

    /** Chosen by the device (a UUID is recommended); 8-64 letters, digits, '-' or '_'. */
    @Column(name = "event_id", nullable = false, updatable = false, length = 64)
    private String eventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    private DeviceEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private IncidentCategory category;

    /** For PANEL_ALARM / PANEL_FAULT: which wired input fired. */
    @Column(name = "input_id")
    private Integer inputId;

    /** The device's own clock. Informational only; the server never trusts it for decisions. */
    @Column(name = "triggered_at", nullable = false)
    private Instant triggeredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    /** The device's persisted event counter, to order events that were queued while it was offline. */
    @Column
    private Long seq;

    /** Sensor readings at the moment of the event, as a JSON object. */
    @Column(columnDefinition = "TEXT")
    private String readings;

    @Column(name = "battery_percent")
    private Integer batteryPercent;

    @Column
    private Integer rssi;

    @Column(name = "firmware_version", length = 40)
    private String firmwareVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DeviceEventOutcome outcome;

    /** Why an event was rejected, or a short note. */
    @Column(length = 200)
    private String detail;

    @Column(name = "incident_id")
    private Long incidentId;

    /** For CANCEL: the eventId of the event being cancelled. */
    @Column(name = "cancels_event_id", length = 64)
    private String cancelsEventId;
}