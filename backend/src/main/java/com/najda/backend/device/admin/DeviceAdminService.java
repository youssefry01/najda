package com.najda.backend.device.admin;

import com.najda.backend.audit.model.AuditLog;
import com.najda.backend.audit.repository.AuditLogRepository;
import com.najda.backend.device.api.DeviceConfigFactory;
import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.dto.DeviceAdminResponse;
import com.najda.backend.device.dto.DeviceDetailResponse;
import com.najda.backend.device.dto.DeviceEventSummary;
import com.najda.backend.device.dto.DeviceHealthResponse;
import com.najda.backend.device.dto.RegisterDeviceRequest;
import com.najda.backend.device.dto.RegisterDeviceResponse;
import com.najda.backend.device.dto.RotateKeyResponse;
import com.najda.backend.device.dto.UpdateDeviceRequest;
import com.najda.backend.device.model.CategoryList;
import com.najda.backend.device.model.Device;
import com.najda.backend.device.model.DeviceHealth;
import com.najda.backend.device.model.DeviceStatus;
import com.najda.backend.device.repository.DeviceEventRepository;
import com.najda.backend.device.repository.DeviceHealthRepository;
import com.najda.backend.device.repository.DeviceRepository;
import com.najda.backend.device.security.DeviceKeyService;
import com.najda.backend.device.service.DeviceConfigService;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.ResourceNotFoundException;
import com.najda.backend.geo.EgyptBoundary;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything an admin can do with a device: register it, change it, commission it, switch it off, rotate its key.
 * Every change is written to the audit log with the admin as actor and the device's responsible person as target.
 *
 * Secrets are never stored. {@code register} and {@code rotateKey} return the secret once; it is derived from the
 * master key, so nothing can be shown again later. A lost secret means a rotation.
 */
@Service
public class DeviceAdminService {

    private static final Duration FALSE_ALARM_WINDOW = Duration.ofDays(30);

    private final DeviceRepository devices;
    private final DeviceHealthRepository healthRepository;
    private final DeviceEventRepository events;
    private final IncidentRepository incidents;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final DeviceKeyService keys;
    private final DeviceConfigService configs;
    private final EgyptBoundary egypt;
    private final DeviceProperties properties;
    private final Clock clock;

    public DeviceAdminService(DeviceRepository devices, DeviceHealthRepository healthRepository,
                              DeviceEventRepository events, IncidentRepository incidents, UserRepository users,
                              AuditLogRepository auditLogs, DeviceKeyService keys, DeviceConfigService configs,
                              EgyptBoundary egypt, DeviceProperties properties, Clock clock) {
        this.devices = devices;
        this.healthRepository = healthRepository;
        this.events = events;
        this.incidents = incidents;
        this.users = users;
        this.auditLogs = auditLogs;
        this.keys = keys;
        this.configs = configs;
        this.egypt = egypt;
        this.properties = properties;
        this.clock = clock;
    }

    // ---- reading -------------------------------------------------------------------------------------------------

    @SuppressWarnings("null")
    @Transactional(readOnly = true)
    public List<DeviceAdminResponse> list() {
        List<Device> all = devices.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
        Map<Long, DeviceHealth> health = healthRepository.findAllById(all.stream().map(Device::getId).toList()).stream()
                .collect(Collectors.toMap(DeviceHealth::getDeviceId, Function.identity()));
        return all.stream().map(device -> toResponse(device, health.get(device.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public DeviceDetailResponse get(Long id) {
        Device device = load(id);
        DeviceHealth health = healthRepository.findById(id).orElse(null);
        List<DeviceEventSummary> recent = events.findTop50ByDeviceIdOrderByReceivedAtDesc(id).stream()
                .map(e -> DeviceEventSummary.of(e, DeviceConfigFactory.parseOverrides(e.getReadings())))
                .toList();
        return new DeviceDetailResponse(toResponse(device, health), recent);
    }

    // ---- registering and changing --------------------------------------------------------------------------------

    @Transactional
    public RegisterDeviceResponse register(Long adminId, RegisterDeviceRequest request) {
        if (!keys.isConfigured()) {
            throw new ConflictException("Device secrets are not configured on this server: set DEVICE_KEY_MASTER first");
        }
        egypt.requireInside(request.latitude(), request.longitude(), "The device location");
        User responsible = requireResponsibleUser(request.responsibleUserId());

        Set<IncidentCategory> allowed = new TreeSet<>(request.allowedCategories());
        Set<IncidentCategory> silent = request.silentCategories() == null
                ? new TreeSet<>() : new TreeSet<>(request.silentCategories());
        DeviceAdminRules.requireSilentSubset(silent, allowed);

        Device device = new Device();
        // A placeholder until the database has given the row its number; the real id is built from it right below.
        device.setPublicId("TMP" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        device.setName(request.name().trim());
        device.setSiteName(request.siteName().trim());
        device.setBuilding(DeviceAdminRules.blankToNull(request.building()));
        device.setFloorLabel(DeviceAdminRules.blankToNull(request.floorLabel()));
        device.setZone(DeviceAdminRules.blankToNull(request.zone()));
        device.setAddress(DeviceAdminRules.blankToNull(request.address()));
        device.setLatitude(request.latitude());
        device.setLongitude(request.longitude());
        device.setResponsibleUser(responsible);
        device.setStatus(DeviceStatus.PROVISIONED);
        device.setTestMode(true);
        device.setAllowedCategories(CategoryList.format(allowed));
        device.setSilentCategories(CategoryList.format(silent));
        device.setCapabilities(DeviceAdminRules.capabilitiesCsv(request.capabilities()));
        device.setInputLabels(DeviceAdminRules.cleanInputLabels(request.inputLabels()));
        device.setConfigOverrides(configs.normalizeOverrides(request.config()));
        device.setCreatedBy(adminId);

        Device saved = devices.saveAndFlush(device);
        saved.setPublicId(String.format("%s-%06d", properties.publicIdPrefix(), saved.getId()));

        audit(adminId, "DEVICE_REGISTERED", saved,
                "device=" + saved.getPublicId() + ", site=" + saved.locationLabel());

        String secret = keys.secretFor(saved.getPublicId(), saved.getKeyVersion());
        return new RegisterDeviceResponse(toResponse(saved, null), secret, saved.getKeyVersion(),
                "Copy this secret into the unit now. It is not stored and cannot be shown again; if it is lost, rotate the key.");
    }

    @Transactional
    public DeviceAdminResponse update(Long adminId, Long id, UpdateDeviceRequest request) {
        Device device = load(id);
        requireNotRetired(device);
        List<String> changed = new ArrayList<>();

        if (request.name() != null) {
            device.setName(request.name().trim());
            changed.add("name");
        }
        if (request.siteName() != null) {
            device.setSiteName(request.siteName().trim());
            changed.add("siteName");
        }
        if (request.building() != null) {
            device.setBuilding(DeviceAdminRules.blankToNull(request.building()));
            changed.add("building");
        }
        if (request.floorLabel() != null) {
            device.setFloorLabel(DeviceAdminRules.blankToNull(request.floorLabel()));
            changed.add("floorLabel");
        }
        if (request.zone() != null) {
            device.setZone(DeviceAdminRules.blankToNull(request.zone()));
            changed.add("zone");
        }
        if (request.address() != null) {
            device.setAddress(DeviceAdminRules.blankToNull(request.address()));
            changed.add("address");
        }
        if ((request.latitude() == null) != (request.longitude() == null)) {
            throw new IllegalArgumentException("Latitude and longitude must be changed together");
        }
        if (request.latitude() != null) {
            egypt.requireInside(request.latitude(), request.longitude(), "The device location");
            device.setLatitude(request.latitude());
            device.setLongitude(request.longitude());
            changed.add("location");
        }
        if (request.responsibleUserId() != null) {
            device.setResponsibleUser(requireResponsibleUser(request.responsibleUserId()));
            changed.add("responsibleUser");
        }
        if (request.allowedCategories() != null) {
            if (request.allowedCategories().isEmpty()) {
                throw new IllegalArgumentException("A device must be allowed to report at least one category");
            }
            device.setAllowedCategories(CategoryList.format(request.allowedCategories()));
            changed.add("allowedCategories");
        }
        if (request.silentCategories() != null) {
            device.setSilentCategories(CategoryList.format(request.silentCategories()));
            changed.add("silentCategories");
        }
        DeviceAdminRules.requireSilentSubset(device.silentCategorySet(), device.allowedCategorySet());
        if (request.capabilities() != null) {
            device.setCapabilities(DeviceAdminRules.capabilitiesCsv(request.capabilities()));
            changed.add("capabilities");
        }
        if (request.inputLabels() != null) {
            Map<Integer, String> cleaned = DeviceAdminRules.cleanInputLabels(request.inputLabels());
            device.getInputLabels().clear();
            device.getInputLabels().putAll(cleaned);
            changed.add("inputLabels");
        }
        if (request.config() != null) {
            device.setConfigOverrides(configs.normalizeOverrides(request.config()));
            device.setConfigVersion(device.getConfigVersion() + 1);
            changed.add("config");
        }

        if (!changed.isEmpty()) {
            audit(adminId, "DEVICE_UPDATED", device, "device=" + device.getPublicId() + ", changed=" + String.join(",", changed));
        }
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    // ---- life cycle ----------------------------------------------------------------------------------------------

    /** PROVISIONED -> ACTIVE, live: from now on its emergencies create incidents. Needs proof that the unit has reported. */
    @Transactional
    public DeviceAdminResponse activate(Long adminId, Long id) {
        Device device = load(id);
        if (device.getStatus() != DeviceStatus.PROVISIONED) {
            throw new ConflictException("Only a provisioned device can be activated (this one is " + device.getStatus() + ")");
        }
        if (!healthRepository.existsById(id)) {
            throw new ConflictException(
                    "This device has never reported. Power it on, send a test event, then activate it");
        }
        device.setStatus(DeviceStatus.ACTIVE);
        device.setTestMode(false);
        device.setConfigVersion(device.getConfigVersion() + 1);
        audit(adminId, "DEVICE_ACTIVATED", device, "device=" + device.getPublicId());
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    @Transactional
    public DeviceAdminResponse disable(Long adminId, Long id, String reason) {
        Device device = load(id);
        if (device.getStatus() == DeviceStatus.DISABLED || device.getStatus() == DeviceStatus.RETIRED) {
            throw new ConflictException("This device is already " + device.getStatus());
        }
        device.setStatus(DeviceStatus.DISABLED);
        device.setDisabledAt(clock.instant());
        device.setDisabledBy(adminId);
        device.setDisabledReason(DeviceAdminRules.blankToNull(reason));
        audit(adminId, "DEVICE_DISABLED", device, "device=" + device.getPublicId()
                + (device.getDisabledReason() == null ? "" : ", reason=" + device.getDisabledReason()));
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    /** DISABLED -> PROVISIONED in test mode: a device that was switched off must be commissioned again. */
    @Transactional
    public DeviceAdminResponse enable(Long adminId, Long id) {
        Device device = load(id);
        if (device.getStatus() != DeviceStatus.DISABLED) {
            throw new ConflictException("Only a disabled device can be enabled (this one is " + device.getStatus() + ")");
        }
        device.setStatus(DeviceStatus.PROVISIONED);
        device.setTestMode(true);
        device.setConfigVersion(device.getConfigVersion() + 1);
        device.setDisabledAt(null);
        device.setDisabledBy(null);
        device.setDisabledReason(null);
        audit(adminId, "DEVICE_ENABLED", device, "device=" + device.getPublicId() + ", must be activated again");
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    /** Permanent. The row stays for the audit trail and for the incidents that point at it. */
    @Transactional
    public DeviceAdminResponse retire(Long adminId, Long id) {
        Device device = load(id);
        if (device.getStatus() == DeviceStatus.RETIRED) {
            throw new ConflictException("This device is already retired");
        }
        device.setStatus(DeviceStatus.RETIRED);
        if (device.getDisabledAt() == null) {
            device.setDisabledAt(clock.instant());
            device.setDisabledBy(adminId);
        }
        audit(adminId, "DEVICE_RETIRED", device, "device=" + device.getPublicId());
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    @Transactional
    public DeviceAdminResponse setTestMode(Long adminId, Long id, boolean enabled) {
        Device device = load(id);
        if (device.getStatus() == DeviceStatus.DISABLED || device.getStatus() == DeviceStatus.RETIRED) {
            throw new ConflictException("The test mode of a " + device.getStatus() + " device cannot be changed");
        }
        if (device.isTestMode() != enabled) {
            device.setTestMode(enabled);
            device.setConfigVersion(device.getConfigVersion() + 1);
            audit(adminId, "DEVICE_TEST_MODE_CHANGED", device, "device=" + device.getPublicId() + ", testMode=" + enabled);
        }
        return toResponse(device, healthRepository.findById(id).orElse(null));
    }

    /** A new secret for the same device. The previous one keeps working for the grace period, so a unit in the field is not locked out. */
    @Transactional
    public RotateKeyResponse rotateKey(Long adminId, Long id) {
        if (!keys.isConfigured()) {
            throw new ConflictException("Device secrets are not configured on this server: set DEVICE_KEY_MASTER first");
        }
        Device device = load(id);
        requireNotRetired(device);

        Instant previousValidUntil = clock.instant().plus(properties.keyRotationGrace());
        device.setKeyVersion(device.getKeyVersion() + 1);
        device.setPreviousKeyValidUntil(previousValidUntil);
        audit(adminId, "DEVICE_KEY_ROTATED", device, "device=" + device.getPublicId() + ", keyVersion=" + device.getKeyVersion());

        String secret = keys.secretFor(device.getPublicId(), device.getKeyVersion());
        return new RotateKeyResponse(secret, device.getKeyVersion(), previousValidUntil,
                "Flash this secret and key version into the unit. The previous key stops working at the time shown.");
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    private Device load(Long id) {
        return devices.findById(id).orElseThrow(() -> new ResourceNotFoundException("Device not found"));
    }

    private static void requireNotRetired(Device device) {
        if (device.getStatus() == DeviceStatus.RETIRED) {
            throw new ConflictException("A retired device cannot be changed");
        }
    }

    @SuppressWarnings("null")
    private User requireResponsibleUser(Long userId) {
        return users.findById(userId).filter(User::isEnabled)
                .orElseThrow(() -> new ResourceNotFoundException("The responsible user was not found or is disabled"));
    }

    private void audit(Long actorId, String action, Device device, String details) {
        AuditLog entry = new AuditLog();
        entry.setActorUserId(actorId);
        entry.setAction(action);
        entry.setTargetUserId(device.getResponsibleUser().getId());
        entry.setDetails(details.length() <= 1000 ? details : details.substring(0, 1000));
        auditLogs.save(entry);
    }

    private DeviceAdminResponse toResponse(Device d, DeviceHealth health) {
        long falseAlarms = incidents.countByDeviceIdAndFalseReportTypeIsNotNullAndFalseReportMarkedAtAfter(
                d.getId(), clock.instant().minus(FALSE_ALARM_WINDOW));
        User user = d.getResponsibleUser();
        String userName = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();

        return new DeviceAdminResponse(
                d.getId(), d.getPublicId(), d.getName(), d.getSiteName(), d.getBuilding(), d.getFloorLabel(), d.getZone(),
                d.getAddress(), d.getLatitude(), d.getLongitude(), user.getId(), userName,
                d.getStatus().name(), d.isTestMode(),
                names(d.allowedCategorySet()), names(d.silentCategorySet()),
                d.getCapabilities().isBlank() ? List.of() : Arrays.asList(d.getCapabilities().split(",")),
                new TreeMap<>(d.getInputLabels()), d.getKeyVersion(), configs.forDevice(d),
                DeviceConfigFactory.parseOverrides(d.getConfigOverrides()),
                d.getCreatedAt(), d.getUpdatedAt(), d.getDisabledAt(), d.getDisabledReason(),
                health == null ? null : DeviceHealthResponse.of(health, DeviceConfigFactory.parseOverrides(health.getReadings())),
                falseAlarms);
    }

    @SuppressWarnings("null")
    private static List<String> names(Collection<IncidentCategory> categories) {
        return categories.stream().map(Enum::name).toList();
    }
}