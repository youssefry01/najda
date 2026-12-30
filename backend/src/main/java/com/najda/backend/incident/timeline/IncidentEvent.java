package com.najda.backend.incident.timeline;

import com.najda.backend.notification.model.JsonMapConverter;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One thing that happened to an incident. Written once: the database refuses every later change (see V3). */
@Entity
@Table(name = "incident_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IncidentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", updatable = false)
    private Incident incident;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 40)
    private IncidentEventType type;

    /** Null when the system did it. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id", updatable = false)
    private User actor;

    /** Short facts such as the unit's plate. Never chat text, medical data or a phone number. */
    @Convert(converter = JsonMapConverter.class)
    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private Map<String, String> details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public IncidentEvent(Incident incident, IncidentEventType type, User actor, Map<String, String> details, Instant createdAt) {
        this.incident = incident;
        this.type = type;
        this.actor = actor;
        this.details = details;
        this.createdAt = createdAt;
    }
}
