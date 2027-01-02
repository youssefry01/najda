package com.najda.backend.firstaid;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.audit.model.AuditLog;
import com.najda.backend.audit.repository.AuditLogRepository;
import com.najda.backend.content.ContentDocument;
import com.najda.backend.content.ContentDocumentRepository;
import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.ResourceNotFoundException;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FirstAidService {

    static final String DOCUMENT_KEY = "first-aid";
    private static final ZoneId EGYPT = ZoneId.of("Africa/Cairo");

    private final ContentDocumentRepository documents;
    private final FirstAidValidator validator;
    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public FirstAidService(ContentDocumentRepository documents, FirstAidValidator validator,
                           AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.documents = documents;
        this.validator = validator;
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    /** Everything, hidden items included: for the editor. */
    @Transactional(readOnly = true)
    public FirstAidDocument getAll() {
        return toDocument(documents.find(DOCUMENT_KEY)
                .orElseThrow(() -> new ResourceNotFoundException("The first-aid section has not been set up")));
    }

    /** What anyone may see today. */
    @Transactional(readOnly = true)
    public FirstAidDocument getPublic() {
        FirstAidDocument all = getAll();
        return new FirstAidDocument(all.version(), all.updatedAt(), all.content().publicView(LocalDate.now(EGYPT)));
    }

    @Transactional
    public FirstAidDocument update(Long actorUserId, UpdateFirstAidRequest request) {
        FirstAidContent content = validator.validate(request.content());
        ContentDocument saved = documents.replace(DOCUMENT_KEY, write(content), request.baseVersion(), actorUserId)
                .orElseThrow(() -> new ConflictException(
                        "Someone else saved this section while you were editing. Reload it and apply your changes again."));

        AuditLog entry = new AuditLog();
        entry.setActorUserId(actorUserId);
        entry.setAction("FIRST_AID_UPDATED");
        entry.setDetails("First-aid section saved as version " + saved.version() + " (" + content.videos().size()
                + " videos, " + content.partners().size() + " partners)");
        auditLogRepository.save(entry);
        return toDocument(saved);
    }

    /** Stores the starting content, only while nothing has been saved yet. */
    void seedIfMissing(FirstAidContent content) {
        documents.insertIfAbsent(DOCUMENT_KEY, write(validator.validate(content)));
    }

    private FirstAidDocument toDocument(ContentDocument document) {
        try {
            return new FirstAidDocument(document.version(), document.updatedAt(),
                    objectMapper.readValue(document.json(), FirstAidContent.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The stored first-aid section is not valid", e);
        }
    }

    private String write(FirstAidContent content) {
        try {
            return objectMapper.writeValueAsString(content);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not store the first-aid section", e);
        }
    }
}
