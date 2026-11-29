package com.najda.backend.device.dto;

import java.util.List;

/** One device with its latest events (newest first). */
public record DeviceDetailResponse(DeviceAdminResponse device, List<DeviceEventSummary> recentEvents) {}