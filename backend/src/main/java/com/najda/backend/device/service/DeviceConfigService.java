package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceConfig;
import com.najda.backend.device.api.DeviceConfigFactory;
import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.model.Device;
import java.util.Map;
import org.springframework.stereotype.Service;

/** The config of one device (global defaults + its own overrides), and validation of overrides an admin sets. */
@Service
public class DeviceConfigService {

    private final DeviceProperties properties;

    public DeviceConfigService(DeviceProperties properties) {
        this.properties = properties;
    }

    public DeviceConfig forDevice(Device device) {
        return DeviceConfigFactory.build(properties.config(), device.getConfigOverrides(),
                device.silentCategorySet(), device.isTestMode(), device.getConfigVersion());
    }

    /**
     * Validates overrides and returns them as JSON to store. The heartbeat interval may not exceed half of the offline
     * threshold, so a healthy device can never be reported offline by its own configuration.
     */
    public String normalizeOverrides(Map<String, Object> overrides) {
        int maxHeartbeatSec = (int) (properties.offlineAfter().toSeconds() / 2);
        return DeviceConfigFactory.normalizeOverrides(properties.config(), overrides, maxHeartbeatSec);
    }
}