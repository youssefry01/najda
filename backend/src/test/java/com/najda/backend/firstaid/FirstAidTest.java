package com.najda.backend.firstaid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.audit.model.AuditLog;
import com.najda.backend.audit.repository.AuditLogRepository;
import com.najda.backend.content.ContentDocument;
import com.najda.backend.content.ContentDocumentRepository;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.firstaid.FirstAidContent.Partner;
import com.najda.backend.firstaid.FirstAidContent.Video;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;

/** What may be saved in the "Learn first aid" section, and what the public gets to see of it. */
class FirstAidTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 10);

    private final FirstAidValidator validator = new FirstAidValidator();
    private final ContentDocumentRepository documents = mock(ContentDocumentRepository.class);
    private final AuditLogRepository auditLogs = mock(AuditLogRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private final FirstAidService service = new FirstAidService(documents, validator, auditLogs, json);

    private static Map<String, String> both(String text) {
        return Map.of("en", text, "ar", text);
    }

    private static Video video(String id, String youtubeId, boolean visible) {
        return new Video(id, youtubeId, "ar", both("CPR"), "BBC", visible);
    }

    private static Partner partner(String website, String logo, String offerEndsOn, boolean visible) {
        return new Partner("centre", both("Centre"), logo, both("Courses"), both("Cairo"), both("15% off"), offerEndsOn,
                website, null, null, visible);
    }

    private static FirstAidContent with(Partner partner) {
        return new FirstAidContent(List.of(), List.of(partner));
    }

    private String refused(FirstAidContent content) {
        return assertThrows(IllegalArgumentException.class, () -> validator.validate(content)).getMessage();
    }

    @Test
    void theStartingContentIsValid() throws Exception {
        try (InputStream in = new ClassPathResource("content/first-aid.json").getInputStream()) {
            FirstAidContent content = validator.validate(json.readValue(in, FirstAidContent.class));
            assertEquals(3, content.videos().size());
            assertTrue(content.partners().isEmpty(), "No centre is shown before one has really joined");
        }
    }

    @Test
    void onlyAYoutubeIdIsAccepted() {
        assertTrue(refused(new FirstAidContent(List.of(video("a", "\"><script>", true)), List.of())).contains("YouTube link"));
    }

    @Test
    void theSameIdCannotBeUsedTwice() {
        Video video = video("a", "kTYtDSWtfbA", true);
        assertTrue(refused(new FirstAidContent(List.of(video, video), List.of())).contains("used twice"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://centre.example", "javascript:alert(1)", "https://", "https://najda.tech@evil.example", "centre"})
    void onlySecureWebsitesAreAccepted(String website) {
        assertTrue(refused(with(partner(website, null, null, true))).contains("https://"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"data:image/svg+xml;base64,PHN2Zz4=", "https://centre.example/logo.png"})
    void aLogoIsASmallPicture(String logo) {
        assertTrue(refused(with(partner("https://centre.example", logo, null, true))).contains("logo"));
    }

    @Test
    void aPartnerNeedsAWayToBeReached() {
        assertTrue(refused(with(partner(null, null, null, true))).contains("add a website"));
    }

    @Test
    void anOfferEndsAfterItsLastDay() {
        FirstAidContent content = validator.validate(with(partner("https://centre.example", null, "2027-01-10", true)));
        assertEquals("15% off", content.publicView(TODAY).partners().getFirst().offer().get("en"));
        assertNull(content.publicView(TODAY.plusDays(1)).partners().getFirst().offer());
        assertTrue(refused(with(partner("https://centre.example", null, "10/01/2027", true))).contains("not a date"));
    }

    @Test
    void hiddenItemsStayWithTheAdmins() throws Exception {
        FirstAidContent content = new FirstAidContent(List.of(video("a", "kTYtDSWtfbA", false), video("b", "yFFptA_IWS0", true)),
                List.of(partner("https://centre.example", null, null, false)));
        when(documents.find(FirstAidService.DOCUMENT_KEY))
                .thenReturn(Optional.of(new ContentDocument("first-aid", json.writeValueAsString(content), 4, Instant.EPOCH, null)));

        FirstAidContent shown = service.getPublic().content();
        assertEquals(List.of("b"), shown.videos().stream().map(Video::id).toList());
        assertTrue(shown.partners().isEmpty());
        assertEquals(content, service.getAll().content());
    }

    @Test
    void savingIsRecordedAndNeverOverwritesAColleague() {
        FirstAidContent content = with(partner("https://centre.example", null, null, true));
        when(documents.replace(eq(FirstAidService.DOCUMENT_KEY), anyString(), eq(1L), anyLong()))
                .thenAnswer(call -> Optional.of(new ContentDocument("first-aid", call.getArgument(1), 2, Instant.EPOCH, 7L)));
        assertEquals(2, service.update(7L, new UpdateFirstAidRequest(1L, content)).version());
        ArgumentCaptor<AuditLog> entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogs).save(entry.capture());
        assertEquals("FIRST_AID_UPDATED", entry.getValue().getAction());

        AuditLogRepository untouched = mock(AuditLogRepository.class);
        when(documents.replace(anyString(), anyString(), eq(0L), anyLong())).thenReturn(Optional.empty());
        assertThrows(ConflictException.class, () -> new FirstAidService(documents, validator, untouched, json)
                .update(7L, new UpdateFirstAidRequest(0L, content)));
        verify(untouched, never()).save(any());
    }
}
