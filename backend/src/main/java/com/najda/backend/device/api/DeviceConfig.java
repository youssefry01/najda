package com.najda.backend.device.api;

import java.util.List;

/**
 * The server-driven config a device receives with every heartbeat. Names are part of the frozen v1 contract. The
 * firmware keeps the same defaults compiled in and uses them until it has a config, so tuning a site never needs a
 * re-flash.
 */
public record DeviceConfig(
        int holdMs,
        int cancelHoldMs,
        int cancelWindowSec,
        int heartbeatSec,
        int heatFixedC,
        int heatRiseCPerMin,
        int heatConfirmSec,
        double smokeFactor,
        int flameSamples,
        int twoOfThreeWindowSec,
        int preAlarmSec,
        List<String> silentCategories,
        boolean testMode,
        int configVersion
) {}