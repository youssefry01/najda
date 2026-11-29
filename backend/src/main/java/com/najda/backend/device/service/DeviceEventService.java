package com.najda.backend.device.service;

import com.najda.backend.device.api.DeviceEventRequest;
import com.najda.backend.device.api.DeviceEventResponse;
import com.najda.backend.device.api.DevicePayloadParser;
import com.najda.backend.device.config.DeviceProperties;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Entry point for POST /api/devices/{id}/events: rate limit, validate, process.
 *
 * Two requests can race (a retry that overtakes its original, the first contact of a new device). The database
 * constraints make one of them fail cleanly; that one is simply run again, and now finds what the winner stored.
 */
@Service
public class DeviceEventService {

    private final DeviceEventProcessor processor;
    private final DeviceRateGuard rateGuard;
    private final DeviceProperties properties;

    public DeviceEventService(DeviceEventProcessor processor, DeviceRateGuard rateGuard, DeviceProperties properties) {
        this.processor = processor;
        this.rateGuard = rateGuard;
        this.properties = properties;
    }

    public DeviceEventResponse process(Long deviceId, byte[] body) {
        rateGuard.check("events", deviceId, properties.maxEventsPerMinute());
        DeviceEventRequest event = DevicePayloadParser.parseEvent(body);
        try {
            return processor.processOnce(deviceId, event);
        } catch (DataIntegrityViolationException | ConcurrencyFailureException raced) {
            return processor.processOnce(deviceId, event);
        }
    }
}