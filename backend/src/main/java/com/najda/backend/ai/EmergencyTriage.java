package com.najda.backend.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Response of POST /v1/emergency/analyze. Advisory only: a human dispatcher decides.
 * Levels are the strings NONE, LOW, MEDIUM, HIGH, CRITICAL. Unknown JSON fields are ignored so the AI service can
 * add fields without breaking the backend.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EmergencyTriage(
        Map<String, ServiceTriage> services,                       // keys: ambulance, fire, police
        @JsonProperty("overall_level") String overallLevel,
        @JsonProperty("ambulance_send_recommended") boolean ambulanceSendRecommended,
        @JsonProperty("questions_to_ask") List<String> questionsToAsk,
        @JsonProperty("needs_human_review") boolean needsHumanReview,
        @JsonProperty("review_reasons") List<String> reviewReasons,
        List<String> notes,
        @JsonProperty("rules_version") String rulesVersion,
        @JsonProperty("rules_status") String rulesStatus,
        @JsonProperty("request_id") String requestId,
        ModelInfo model,
        @JsonProperty("latency_ms") long latencyMs
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceTriage(
            String level,
            String recommendation,
            @JsonProperty("rules_fired") List<String> rulesFired,
            Map<String, String> evidence                           // flag -> exact quote from the caller's report
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelInfo(String name, String provider,
                            @JsonProperty("prompt_version") String promptVersion,
                            @JsonProperty("rules_version") String rulesVersion) {}

    public ServiceTriage service(String name) {
        return services == null ? null : services.get(name);
    }
}
