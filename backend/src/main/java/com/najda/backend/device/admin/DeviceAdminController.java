package com.najda.backend.device.admin;

import com.najda.backend.device.dto.DeviceAdminResponse;
import com.najda.backend.device.dto.DeviceDetailResponse;
import com.najda.backend.device.dto.DisableDeviceRequest;
import com.najda.backend.device.dto.RegisterDeviceRequest;
import com.najda.backend.device.dto.RegisterDeviceResponse;
import com.najda.backend.device.dto.RotateKeyResponse;
import com.najda.backend.device.dto.TestModeRequest;
import com.najda.backend.device.dto.UpdateDeviceRequest;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.user.model.User;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin console API for registered devices. Admins and super admins only. A state that does not allow the action
 * answers 409 with {"error": ...}, like the other admin endpoints; an unknown device is a 404 and invalid input a 400,
 * both from the application-wide handler.
 */
@RestController
@RequestMapping("/api/admin/devices")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class DeviceAdminController {

    private final DeviceAdminService service;

    public DeviceAdminController(DeviceAdminService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<?> register(@AuthenticationPrincipal User admin, @Valid @RequestBody RegisterDeviceRequest request) {
        return conflictAs409(() -> {
            RegisterDeviceResponse created = service.register(admin.getId(), request);
            return ResponseEntity.status(201).body(created);
        });
    }

    @GetMapping
    public ResponseEntity<List<DeviceAdminResponse>> list() {
        return ResponseEntity.ok(service.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<DeviceDetailResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<?> update(@AuthenticationPrincipal User admin, @PathVariable Long id,
                                    @Valid @RequestBody UpdateDeviceRequest request) {
        return conflictAs409(() -> ResponseEntity.ok(service.update(admin.getId(), id, request)));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<?> activate(@AuthenticationPrincipal User admin, @PathVariable Long id) {
        return conflictAs409(() -> ResponseEntity.ok(service.activate(admin.getId(), id)));
    }

    @PostMapping("/{id}/disable")
    public ResponseEntity<?> disable(@AuthenticationPrincipal User admin, @PathVariable Long id,
                                     @Valid @RequestBody(required = false) DisableDeviceRequest request) {
        String reason = request == null ? null : request.reason();
        return conflictAs409(() -> ResponseEntity.ok(service.disable(admin.getId(), id, reason)));
    }

    @PostMapping("/{id}/enable")
    public ResponseEntity<?> enable(@AuthenticationPrincipal User admin, @PathVariable Long id) {
        return conflictAs409(() -> ResponseEntity.ok(service.enable(admin.getId(), id)));
    }

    @PostMapping("/{id}/retire")
    public ResponseEntity<?> retire(@AuthenticationPrincipal User admin, @PathVariable Long id) {
        return conflictAs409(() -> ResponseEntity.ok(service.retire(admin.getId(), id)));
    }

    @PostMapping("/{id}/rotate-key")
    public ResponseEntity<?> rotateKey(@AuthenticationPrincipal User admin, @PathVariable Long id) {
        return conflictAs409(() -> {
            RotateKeyResponse rotated = service.rotateKey(admin.getId(), id);
            return ResponseEntity.ok(rotated);
        });
    }

    @PutMapping("/{id}/test-mode")
    public ResponseEntity<?> testMode(@AuthenticationPrincipal User admin, @PathVariable Long id,
                                      @Valid @RequestBody TestModeRequest request) {
        return conflictAs409(() -> ResponseEntity.ok(service.setTestMode(admin.getId(), id, request.enabled())));
    }

    private static ResponseEntity<?> conflictAs409(Supplier<ResponseEntity<?>> action) {
        try {
            return action.get();
        } catch (ConflictException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }
}