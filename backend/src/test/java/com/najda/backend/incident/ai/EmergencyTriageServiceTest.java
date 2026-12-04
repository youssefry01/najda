package com.najda.backend.incident.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.incident.ai.IncidentEvidence.Item;
import com.najda.backend.incident.ai.IncidentEvidence.Kind;
import com.najda.backend.incident.model.AiPriority;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.ReportedFor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EmergencyTriageServiceTest {

    private static IncidentEvidence evidence(Item... items) {
        return new IncidentEvidence(1L, IncidentCategory.MEDICAL, 0, ReportedFor.OTHER, 30.0, 31.0,
                Instant.EPOCH, List.of(items));
    }

    @Test
    void retriesAfterOneThreeTenAndTwentyMinutesThenGivesUp() {
        Instant t = Instant.parse("2026-12-01T10:00:00Z");
        EmergencyTriageService.Retry r = EmergencyTriageService.nextRetry(null, t);
        assertEquals(1, r.failures());
        assertEquals(t.plusSeconds(60), r.notBefore());
        r = EmergencyTriageService.nextRetry(r, t);
        assertEquals(t.plusSeconds(180), r.notBefore());
        r = EmergencyTriageService.nextRetry(r, t);
        assertEquals(t.plusSeconds(600), r.notBefore());
        r = EmergencyTriageService.nextRetry(r, t);
        assertEquals(t.plusSeconds(1200), r.notBefore());
        r = EmergencyTriageService.nextRetry(r, t);
        assertEquals(5, r.failures());
        assertEquals(null, r.notBefore());
        assertEquals(t, r.lastFailure());
    }

    @Test
    void mapsTheOverallLevelToAQueuePriorityButKeepsTheQuickOneForNone() {
        assertEquals(Optional.of(AiPriority.CRITICAL), EmergencyTriageService.toPriority("CRITICAL"));
        assertEquals(Optional.of(AiPriority.LOW), EmergencyTriageService.toPriority("low"));
        assertEquals(Optional.empty(), EmergencyTriageService.toPriority("NONE"));
        assertEquals(Optional.empty(), EmergencyTriageService.toPriority(null));
    }

    @Test
    void asksFollowUpQuestionsInTheReportersLanguage() {
        assertEquals("ar-EG", EmergencyTriageService.language("الحقونا في حريقة"));
        assertEquals("ar-EG", EmergencyTriageService.language("fire في الشقة"));
        assertEquals("en", EmergencyTriageService.language("There is a fire next door"));
    }

    @Test
    void sendsOnlyRealContentWithTheCallersWordsFirst() {
        String report = EmergencyTriageService.report(evidence(
                new Item(Kind.REPORTER_MESSAGE, "my father collapsed", true),
                new Item(Kind.VOICE_NOTE, "he is not breathing", true),
                new Item(Kind.PHOTO, "[attachment present but could not be analysed]", false)));
        assertEquals("my father collapsed\n\n(voice note) he is not breathing", report);
    }

    @Test
    void capsTheReportAtTheServiceLimit() {
        String report = EmergencyTriageService.report(evidence(new Item(Kind.REPORTER_MESSAGE, "x".repeat(5000), true)));
        assertEquals(4000, report.length());
    }

    @Test
    void waitsForAttachmentsStillBeingAnalysed() {
        assertTrue(evidence(new Item(Kind.VOICE_NOTE, IncidentEvidence.IN_PROGRESS, false)).hasAnalysisInProgress());
        assertTrue(!evidence(new Item(Kind.VOICE_NOTE, "[attachment present but could not be analysed]", false))
                .hasAnalysisInProgress());
    }
}
