package com.najda.backend.device.dto;

import jakarta.validation.constraints.Size;

public record DisableDeviceRequest(@Size(max = 255) String reason) {}