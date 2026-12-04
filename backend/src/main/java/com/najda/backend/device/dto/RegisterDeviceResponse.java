package com.najda.backend.device.dto;

/**
 * Returned once, when a device is registered. {@code secret} is what gets flashed into the unit: it is NOT stored
 * anywhere and cannot be shown again. If it is lost, rotate the key.
 */
public record RegisterDeviceResponse(DeviceAdminResponse device, String secret, int keyVersion, String note) {}