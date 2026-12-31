package com.najda.backend.incident.model;

import com.najda.backend.user.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "incidents")
@Getter
@Setter
@NoArgsConstructor
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The account the report was filed under. Null only for a phone report: the caller has no account. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "citizen_id")
    private User citizen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentCategory category;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_source", nullable = false)
    private LocationSource locationSource;

    private String address;

    @Column(nullable = false)
    private Integer injuredCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentStatus status = IncidentStatus.NEW;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentSource source = IncidentSource.CITIZEN_APP;
    
    /**
     * The reporter allowed responders to see their medical profile for this incident.
     * Only ever true when they also have standing consent on their profile.
     */
    @Column(name = "share_medical_profile", nullable = false)
    private boolean shareMedicalProfile = false;

    /**
     * Who the emergency is about. For OTHER the reporter's medical profile is never shared (it describes
     * the reporter, not the patient) and responders see a "reported for someone else" notice.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "reported_for", nullable = false, length = 10)
    private ReportedFor reportedFor = ReportedFor.SELF;

    // ---- set only for incidents raised by a registered device (source = SENSOR_DEVICE) ----------------

    /** The device that raised this incident; null for citizen reports. Devices are retired, never deleted. */
    @Column(name = "device_id", updatable = false)
    private Long deviceId;

    /** The unit's name and place as they were when the incident was raised (a later rename must not rewrite history). */
    @Column(name = "device_label", length = 200, updatable = false)
    private String deviceLabel;

    /** BUTTON, AUTO_FIRE or PANEL_ALARM. */
    @Column(name = "device_trigger_type", length = 20, updatable = false)
    private String deviceTriggerType;

    /** The device's sensor readings at that moment, as a JSON object. */
    @Column(name = "device_readings", columnDefinition = "TEXT", updatable = false)
    private String deviceReadings;

    // ---- set only for incidents reported by phone (source = PHONE_CALL) ----------------------------------

    /** The dispatcher who took the call. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_by_id", updatable = false)
    private User reportedBy;

    @Convert(converter = MessageContentConverter.class)
    @Column(name = "caller_name", columnDefinition = "TEXT")
    private String callerName;

    @Convert(converter = MessageContentConverter.class)
    @Column(name = "caller_phone", columnDefinition = "TEXT")
    private String callerPhone;

    /**
     * Client-generated id that makes submission idempotent: a retry of the same
     * report returns the incident already created. Null for clients that do not
     * send one. Unique per citizen, or per dispatcher for a phone report.
     */
    @Column(name = "client_request_id", length = 64, updatable = false)
    private String clientRequestId;

    @ManyToOne
    @JoinColumn(name = "duplicate_of_incident_id")
    private Incident duplicateOf;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_priority")
    private AiPriority aiPriority;

    @Column(name = "ai_confidence")
    private Double aiConfidence;

    @ManyToOne
    @JoinColumn(name = "ai_suggested_duplicate_of_id")
    private Incident aiSuggestedDuplicateOf;

    private Double aiDuplicateConfidence;

    /** Emergency triage JSON from the AI service (see EmergencyTriage). Null until the model has analysed it. */
    @Column(name = "ai_triage", columnDefinition = "text")
    private String aiTriage;

    @Column(name = "ai_triage_at")
    private Instant aiTriageAt;

    /** IncidentEvidence.fingerprint() of the evidence the triage read. */
    @Column(name = "ai_triage_fingerprint", length = 64)
    private String aiTriageFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_category", length = 30)
    private CancellationCategory cancellationCategory;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "false_report_type", length = 20)
    private FalseReportType falseReportType;

    @Column(name = "false_report_marked_at")
    private Instant falseReportMarkedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "false_report_marked_by")
    private User falseReportMarkedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "incident", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<IncidentMedia> media = new ArrayList<>();

    @OneToMany(mappedBy = "incident")
    private List<Mission> missions = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** The dispatcher handling this incident; null while it waits for someone to take it. See IncidentOwnership. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(name = "owned_since")
    private Instant ownedSince;

    @Version
    private Long version;

    /** Is this the account the report was filed under? False for everyone on a phone report. */
    public boolean isReportedBy(Long userId) {
        return citizen != null && citizen.getId().equals(userId);
    }

    public boolean isOwnedBy(Long userId) {
        return owner != null && owner.getId().equals(userId);
    }
}