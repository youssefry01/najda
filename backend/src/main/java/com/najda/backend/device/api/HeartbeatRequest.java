package com.najda.backend.device.api;

import java.util.List;
import java.util.Map;

/** A validated heartbeat (the body of POST /api/devices/{id}/heartbeat). Built by {@link DevicePayloadParser}. */
public record HeartbeatRequest(
        Integer battery,
        Integer rssi,
        Long uptimeSeconds,
        String firmware,
        Map<String, Object> readings,
        boolean tamper,
        List<String> faults,
        Integer queueDepth,
        Integer configVersion
) {}