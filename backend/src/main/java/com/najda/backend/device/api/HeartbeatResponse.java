package com.najda.backend.device.api;

/** The answer to POST /api/devices/{id}/heartbeat: the clock, the device's status, and its current config. */
public record HeartbeatResponse(long serverTime, String deviceStatus, DeviceConfig config) {}