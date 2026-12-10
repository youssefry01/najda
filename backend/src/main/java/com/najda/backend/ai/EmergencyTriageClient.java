package com.najda.backend.ai;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Client for the Python AI service's emergency-report triage (LLM fact extraction + rules).
 *
 * Slow (minutes on the CPU server): never call it on a request thread; use it from an @Async method / the incident AI pipeline.
 * It throws on any failure (timeout, 4xx/5xx, bad key). Callers must treat that as "no triage available",
 * never as "not urgent".
 */
@Component
public class EmergencyTriageClient {

    private final RestClient client;
    private final boolean enabled;

    public EmergencyTriageClient(@Qualifier("aiTriageRestClient") RestClient client,
                                 @Value("${najda.ai.enabled:true}") boolean enabled,
                                 @Value("${najda.ai.api-key:}") String apiKey) {
        this.client = client;
        this.enabled = enabled && !apiKey.isBlank();   // no key configured => feature off, backend unaffected
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** @param language language of the follow-up questions: "en" or "ar-EG" (the report itself can be either). */
    public EmergencyTriage analyze(String report, String language, String requestId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("report", report);
        body.put("language", language);
        if (requestId != null) body.put("request_id", requestId);
        return client.post()
                .uri("/v1/emergency/analyze")
                .body(body)
                .retrieve()
                .body(EmergencyTriage.class);
    }
}
