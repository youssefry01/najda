package com.najda.backend.device.model;

/**
 * Life cycle of a registered device.
 *
 * PROVISIONED: registered, secret issued, not yet commissioned. Events are accepted but never create an incident.
 * ACTIVE:      commissioned. Emergency events create incidents (unless the device is in test mode).
 * DISABLED:    switched off by an admin (lost, stolen, misbehaving). Every request is refused with 403.
 * RETIRED:     permanently removed from service. Kept for the audit trail, never deleted.
 */
public enum DeviceStatus {
    PROVISIONED, ACTIVE, DISABLED, RETIRED
}