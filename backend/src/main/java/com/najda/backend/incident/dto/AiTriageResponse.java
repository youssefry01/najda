package com.najda.backend.incident.dto;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.ai.EmergencyTriage;
import com.najda.backend.unit.model.UnitType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The emergency triage of an incident as the dashboards show it. Advisory only: a dispatcher decides.
 *
 * @param overallLevel         NONE, LOW, MEDIUM, HIGH or CRITICAL (NONE = the model found nothing urgent)
 * @param services             one entry per emergency service, always in the order ambulance, fire, police
 * @param recommendedUnitTypes unit types worth sending now: every service at HIGH or CRITICAL (and the ambulance
 *                             whenever the model recommends sending one)
 * @param analyzedAt           when the model produced it; the incident may have new evidence since
 */
public record AiTriageResponse(
        String overallLevel,
        List<ServiceLevel> services,
        List<UnitType> recommendedUnitTypes,
        boolean ambulanceSendRecommended,
        List<String> questionsToAsk,
        boolean needsHumanReview,
        List<String> reviewReasons,
        String model,
        String rulesVersion,
        Instant analyzedAt
) {
    /**
     * @param evidence flag -> the exact words of the report it was read from
     */
    public record ServiceLevel(String service, UnitType unitType, String level, boolean recommended,
                               String recommendation, Map<String, String> evidence) {}

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private static final Set<String> SEND_LEVELS = Set.of("HIGH", "CRITICAL");
    private static final List<Map.Entry<String, UnitType>> SERVICES = List.of(
            Map.entry("ambulance", UnitType.AMBULANCE),
            Map.entry("fire", UnitType.FIRE_TRUCK),
            Map.entry("police", UnitType.POLICE_CAR));

    /** Null when there is no triage yet, or the stored JSON can't be read (never breaks the incident response). */
    public static AiTriageResponse from(String json, Instant analyzedAt) {
        if (json == null || json.isBlank()) return null;
        try {
            return of(MAPPER.readValue(json, EmergencyTriage.class), analyzedAt);
        } catch (Exception e) {
            return null;
        }
    }

    static AiTriageResponse of(EmergencyTriage t, Instant analyzedAt) {
        List<ServiceLevel> services = new ArrayList<>();
        List<UnitType> recommended = new ArrayList<>();
        for (Map.Entry<String, UnitType> s : SERVICES) {
            EmergencyTriage.ServiceTriage st = t.service(s.getKey());
            String level = st == null || st.level() == null ? "NONE" : st.level().toUpperCase();
            boolean send = SEND_LEVELS.contains(level)
                    || (s.getValue() == UnitType.AMBULANCE && t.ambulanceSendRecommended());
            if (send) recommended.add(s.getValue());
            services.add(new ServiceLevel(s.getKey(), s.getValue(), level, send,
                    st == null ? null : st.recommendation(),
                    st == null || st.evidence() == null ? Map.of() : st.evidence()));
        }
        return new AiTriageResponse(
                t.overallLevel(), services, recommended, t.ambulanceSendRecommended(),
                t.questionsToAsk() == null ? List.of() : t.questionsToAsk(),
                t.needsHumanReview(),
                t.reviewReasons() == null ? List.of() : t.reviewReasons(),
                t.model() == null ? null : t.model().name(),
                t.model() != null && t.model().rulesVersion() != null ? t.model().rulesVersion() : t.rulesVersion(),
                analyzedAt);
    }
}
