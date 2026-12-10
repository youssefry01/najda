package com.najda.backend.incident.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.najda.backend.unit.model.UnitType;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AiTriageResponseTest {

    // Shape of a real /v1/emergency/analyze answer (trimmed), including a field the backend doesn't know.
    private static final String JSON = """
            {"services":{
               "ambulance":{"level":"CRITICAL","recommendation":"Send an ambulance now","rules_fired":["stab"],
                            "evidence":{"stab_wound":"ضرب صاحبي بسكينة"}},
               "fire":{"level":"NONE","recommendation":null,"rules_fired":[],"evidence":{}},
               "police":{"level":"HIGH","recommendation":"Send police","rules_fired":["assault"],"evidence":{}}},
             "overall_level":"CRITICAL","ambulance_send_recommended":true,
             "questions_to_ask":["الحادثة فين بالظبط؟"],"needs_human_review":true,"review_reasons":["draft rules"],
             "notes":[],"rules_version":"v1.9","request_id":"incident-7",
             "model":{"name":"qwen3.5:4b","provider":"ollama","prompt_version":"v11","rules_version":"v1.9-caller-patient",
                      "fallback_used":false},
             "latency_ms":98000,"flags":{"x":1}}
            """;

    @SuppressWarnings("null")
    @Test
    void recommendsAUnitTypeForEveryServiceAtHighOrAbove() {
        AiTriageResponse t = AiTriageResponse.from(JSON, Instant.EPOCH);
        assertEquals("CRITICAL", t.overallLevel());
        assertEquals(List.of(UnitType.AMBULANCE, UnitType.POLICE_CAR), t.recommendedUnitTypes());
        assertEquals(List.of("ambulance", "fire", "police"), t.services().stream().map(AiTriageResponse.ServiceLevel::service).toList());
        assertEquals("ضرب صاحبي بسكينة", t.services().get(0).evidence().get("stab_wound"));
        assertEquals("NONE", t.services().get(1).level());
        assertEquals("qwen3.5:4b", t.model());
        assertEquals("v1.9-caller-patient", t.rulesVersion());
    }

    @Test
    void neverBreaksTheIncidentResponse() {
        assertNull(AiTriageResponse.from(null, null));
        assertNull(AiTriageResponse.from("not json", null));
    }
}
