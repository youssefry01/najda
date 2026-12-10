package com.najda.backend.device.model;

import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.user.model.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A registered piece of hardware (the Smart Emergency Kit, or any later device). Admin-managed: the live state a
 * device reports about itself (last seen, battery, readings) lives in {@link DeviceHealth}, so a heartbeat never
 * touches this row.
 *
 * The device never sends its location. The server uses the registered coordinates below, so a kit that is moved
 * needs a database change, not a new firmware.
 */
@Entity
@Table(name = "devices")
@Getter
@Setter
@NoArgsConstructor
public class Device {

    private static final int MAX_LABEL = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The id printed on the unit and used in the API path, e.g. NJD-KIT-000123. */
    @Column(name = "public_id", nullable = false, length = 32, unique = true)
    private String publicId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "site_name", nullable = false, length = 120)
    private String siteName;

    @Column(length = 120)
    private String building;

    @Column(name = "floor_label", length = 40)
    private String floorLabel;

    @Column(length = 120)
    private String zone;

    @Column(length = 255)
    private String address;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    /** The person who answers for this device: raises its incidents and gets its alerts. Never a device-only account. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "responsible_user_id", nullable = false)
    private User responsibleUser;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeviceStatus status = DeviceStatus.PROVISIONED;

    /** While true no event creates an incident, whatever the status. New devices start in test mode. */
    @Column(name = "test_mode", nullable = false)
    private boolean testMode = true;

    /** Comma-separated categories this device may report ("MEDICAL,POLICE,FIRE"). Anything else is rejected. */
    @Column(name = "allowed_categories", nullable = false, length = 64)
    private String allowedCategories = "";

    /** Categories whose button gives no sound or light on the unit (a silent police alarm). */
    @Column(name = "silent_categories", nullable = false, length = 64)
    private String silentCategories = "";

    /** Informational: what the unit has fitted (BUTTONS,HEAT,SMOKE,FLAME,PANEL,TAMPER). */
    @Column(nullable = false, length = 120)
    private String capabilities = "";

    /** The secret is derived from (master key, public id, key version). Rotating bumps this number. */
    @Column(name = "key_version", nullable = false)
    private int keyVersion = 1;

    /** After a rotation the previous version stays valid until this moment, so a unit in the field is not locked out. */
    @Column(name = "previous_key_valid_until")
    private Instant previousKeyValidUntil;

    /** JSON object with per-device overrides of the server-driven config (for example a hot kitchen's heat threshold). */
    @Column(name = "config_overrides", columnDefinition = "TEXT")
    private String configOverrides;

    @Column(name = "config_version", nullable = false)
    private int configVersion = 1;

    /** Panel or sensor input number -> zone label, for sites that wire several relays of an existing fire panel. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "device_inputs", joinColumns = @JoinColumn(name = "device_id"))
    @MapKeyColumn(name = "input_id")
    @Column(name = "label", nullable = false, length = 100)
    private Map<Integer, String> inputLabels = new HashMap<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "disabled_at")
    private Instant disabledAt;

    @Column(name = "disabled_by")
    private Long disabledBy;

    @Column(name = "disabled_reason", length = 255)
    private String disabledReason;

    @Version
    private Long version;

    // ---- derived values (not columns) ----------------------------------------------------------------

    public Set<IncidentCategory> allowedCategorySet() {
        return CategoryList.parse(allowedCategories);
    }

    public Set<IncidentCategory> silentCategorySet() {
        return CategoryList.parse(silentCategories);
    }

    public boolean allows(IncidentCategory category) {
        return category != null && allowedCategorySet().contains(category);
    }

    /** "Compound A, Building B, Floor 3, Kitchen": the registered place, as one readable line. */
    @SuppressWarnings("null")
    public String locationLabel() {
        return Stream.of(siteName, building, floorLabel, zone)
                .filter(part -> part != null && !part.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(", "));
    }

    /** What a dispatcher sees on an incident: the unit's name and where it is. */
    public String displayLabel() {
        String label = name + " - " + locationLabel();
        return label.length() <= MAX_LABEL ? label : label.substring(0, MAX_LABEL);
    }
}