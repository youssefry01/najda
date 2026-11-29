package com.najda.backend.device.controller;

import com.najda.backend.device.api.DeviceApiException;
import com.najda.backend.device.api.DeviceEventResponse;
import com.najda.backend.device.api.DeviceStatusResponse;
import com.najda.backend.device.api.HeartbeatResponse;
import com.najda.backend.device.security.AuthenticatedDevice;
import com.najda.backend.device.service.DeviceEventService;
import com.najda.backend.device.service.DeviceHeartbeatService;
import com.najda.backend.device.service.DeviceStatusService;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The firmware-facing API, protocol v1. Every request here has already been authenticated by the device security
 * chain (signed request, fresh clock, unused nonce); the device is the {@link AuthenticatedDevice} principal.
 *
 * The bodies are taken as raw bytes on purpose: they are validated by the parser against exactly the bytes that were
 * signed. Errors use the device error format ({code, message, serverTime}), handled by this controller's own
 * exception handlers so they never fall into the application-wide error format.
 */
@RestController
@RequestMapping("/api/devices/{deviceId}")
public class DeviceController {

    private static final Logger log = LoggerFactory.getLogger(DeviceController.class);

    private final DeviceEventService eventService;
    private final DeviceHeartbeatService heartbeatService;
    private final DeviceStatusService statusService;
    private final Clock clock;

    public DeviceController(DeviceEventService eventService, DeviceHeartbeatService heartbeatService,
                            DeviceStatusService statusService, Clock clock) {
        this.eventService = eventService;
        this.heartbeatService = heartbeatService;
        this.statusService = statusService;
        this.clock = clock;
    }

    @PostMapping("/events")
    public ResponseEntity<DeviceEventResponse> events(@AuthenticationPrincipal AuthenticatedDevice device,
                                                      @PathVariable String deviceId,
                                                      @RequestBody(required = false) byte[] body) {
        requireSameDevice(device, deviceId);
        DeviceEventResponse response = eventService.process(device.id(), body);
        return ResponseEntity.status(response.httpStatus()).body(response);
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<HeartbeatResponse> heartbeat(@AuthenticationPrincipal AuthenticatedDevice device,
                                                       @PathVariable String deviceId,
                                                       @RequestBody(required = false) byte[] body) {
        requireSameDevice(device, deviceId);
        return ResponseEntity.ok(heartbeatService.heartbeat(device.id(), body));
    }

    @GetMapping("/status")
    public ResponseEntity<DeviceStatusResponse> status(@AuthenticationPrincipal AuthenticatedDevice device,
                                                       @PathVariable String deviceId) {
        requireSameDevice(device, deviceId);
        return ResponseEntity.ok(statusService.status(device.id()));
    }

    private static void requireSameDevice(AuthenticatedDevice device, String deviceId) {
        if (device == null || !device.publicId().equals(deviceId)) {
            throw new DeviceApiException(403, "FORBIDDEN", "Not allowed.");
        }
    }

    // ---- errors in the device format -----------------------------------------------------------------------------

    @ExceptionHandler(DeviceApiException.class)
    public ResponseEntity<Map<String, Object>> onDeviceError(DeviceApiException e) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(e.status());
        if (e.retryAfter() != null) {
            response.header("Retry-After", String.valueOf(Math.max(1, e.retryAfter().toSeconds())));
        }
        return response.body(errorBody(e.code(), e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> onUnreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.status(400).body(errorBody("INVALID_PAYLOAD", "The request body could not be read."));
    }

    /** Anything unexpected: the firmware treats 5xx as "retry later", which is the right answer for a server fault. */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> onUnexpected(RuntimeException e) {
        log.error("Unexpected error while handling a device request", e);
        return ResponseEntity.status(500).body(errorBody("INTERNAL_ERROR", "The server could not process the request."));
    }

    private Map<String, Object> errorBody(String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("serverTime", clock.instant().getEpochSecond());
        return body;
    }
}