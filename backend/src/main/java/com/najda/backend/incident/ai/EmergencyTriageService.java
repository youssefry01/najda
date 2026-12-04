package com.najda.backend.incident.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.ai.EmergencyTriage;
import com.najda.backend.ai.EmergencyTriageClient;
import com.najda.backend.incident.model.AiPriority;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.service.IncidentEventPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Second, slower opinion on an incident: the AI team's emergency model (ai service, /v1/emergency/analyze).
 *
 * Hybrid flow: OpenRouter scores the priority within seconds; this triage follows ~1.5-2 minutes later (CPU model),
 * replaces that priority with its overall level and adds per-service levels (ambulance / fire / police), the
 * recommended unit types, the quotes it based them on and the questions a dispatcher should ask.
 *
 * Advisory and best-effort, like every AI step: any failure is logged and the incident keeps its quick priority.
 * Reports run one at a time on a dedicated thread; an incident already waiting is not queued twice, and a result
 * is dropped when the evidence changed while the model was reading it (the change queued a fresh run).
 *
 * Retries: a failed run (ai service restarting, model busy, timeout) is tried again after 1, 3, 10 and 20 minutes,
 * then given up. A sweep every minute also picks up recent open incidents that never got a triage, so work lost
 * to a restart or deploy (the queue lives in memory) is redone. A dispatcher's "retry AI" starts over at once.
 */
@Service
public class EmergencyTriageService {

    private static final Logger log = LoggerFactory.getLogger(EmergencyTriageService.class);
    private static final int MAX_REPORT_CHARS = 4000;   // the ai service's limit (max_report_length)
    private static final int WRITE_ATTEMPTS = 3;
    private static final Pattern ARABIC = Pattern.compile("\\p{InArabic}");
    /** Wait before retry n (1-based). After the last one the incident keeps its quick priority. */
    static final List<Duration> RETRY_DELAYS = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(3), Duration.ofMinutes(10), Duration.ofMinutes(20));
    /** The sweep only looks this far back: older incidents were handled (or given up on) long ago. */
    private static final Duration SWEEP_WINDOW = Duration.ofHours(3);
    private static final List<IncidentStatus> CLOSED = List.of(IncidentStatus.RESOLVED, IncidentStatus.CANCELLED);

    private final EmergencyTriageClient client;
    private final IncidentEvidenceAssembler assembler;
    private final IncidentRepository incidentRepository;
    private final IncidentEventPublisher incidentEventPublisher;
    private final TransactionTemplate tx;
    private final ObjectMapper mapper;
    private final Executor executor;
    private final boolean enabled;
    private final Clock clock;
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();     // waiting for the thread
    private final Set<Long> running = ConcurrentHashMap.newKeySet();    // waiting or being analysed
    private final Map<Long, Retry> retries = new ConcurrentHashMap<>();

    /**
     * @param failures    failed runs so far
     * @param notBefore   when the next try is due; null once given up
     * @param lastFailure when the last run failed
     */
    record Retry(int failures, Instant notBefore, Instant lastFailure) {}

    public EmergencyTriageService(EmergencyTriageClient client,
                                  IncidentEvidenceAssembler assembler,
                                  IncidentRepository incidentRepository,
                                  IncidentEventPublisher incidentEventPublisher,
                                  TransactionTemplate tx,
                                  ObjectMapper mapper,
                                  @Qualifier("triageExecutor") Executor executor,
                                  @Value("${najda.ai.triage-enabled:true}") boolean triageEnabled,
                                  Clock clock) {
        this.client = client;
        this.assembler = assembler;
        this.incidentRepository = incidentRepository;
        this.incidentEventPublisher = incidentEventPublisher;
        this.tx = tx;
        this.mapper = mapper;
        this.executor = executor;
        this.enabled = triageEnabled && client.isEnabled();
        this.clock = clock;
    }

    /** Queue a triage of the incident's current evidence. Returns at once; never throws. */
    public void submit(Long incidentId) {
        submit(incidentId, false);
    }

    /**
     * A dispatcher asked for the AI again: forget earlier failures and analyse even if this evidence was already
     * triaged (the result may have looked wrong, or the model was changed).
     */
    public void retryNow(Long incidentId) {
        retries.remove(incidentId);
        submit(incidentId, true);
    }

    private void submit(Long incidentId, boolean force) {
        if (!enabled || !queued.add(incidentId)) return;   // already waiting: that run will read the newest evidence
        running.add(incidentId);
        try {
            executor.execute(() -> {
                queued.remove(incidentId);   // from now on a new change must queue its own run
                try {
                    run(incidentId, force);
                    retries.remove(incidentId);
                } catch (Exception e) {
                    scheduleRetry(incidentId, e);
                } finally {
                    if (!queued.contains(incidentId)) running.remove(incidentId);
                }
            });
        } catch (RejectedExecutionException e) {
            queued.remove(incidentId);
            running.remove(incidentId);
            log.warn("AI triage queue full, incident {} will be picked up by the next sweep", incidentId);
        }
    }

    private void scheduleRetry(Long incidentId, Exception e) {
        Retry next = retries.compute(incidentId, (id, prev) -> nextRetry(prev, Instant.now(clock)));
        if (next.notBefore() == null) {
            log.warn("AI triage failed for incident {} after {} attempts, giving up: {}",
                    incidentId, next.failures(), e.getMessage());
        } else {
            log.warn("AI triage failed for incident {} (attempt {}), retrying at {}: {}",
                    incidentId, next.failures(), next.notBefore(), e.getMessage());
        }
    }

    static Retry nextRetry(Retry prev, Instant now) {
        int failures = prev == null ? 1 : prev.failures() + 1;
        Instant due = failures > RETRY_DELAYS.size() ? null : now.plus(RETRY_DELAYS.get(failures - 1));
        return new Retry(failures, due, now);
    }

    /**
     * Every minute: run the retries that are due, and pick up recent open incidents without any triage (their run
     * was lost to a restart, or never queued). Incidents already waiting, running or given up on are left alone.
     */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT2M")
    public void sweep() {
        if (!enabled) return;
        Instant now = Instant.now(clock);
        // Given-up entries only need to outlive the sweep window (so the sweep below doesn't restart them).
        retries.entrySet().removeIf(e -> e.getValue().notBefore() == null
                && e.getValue().lastFailure().isBefore(now.minus(SWEEP_WINDOW)));
        retries.forEach((id, retry) -> {
            if (retry.notBefore() != null && !now.isBefore(retry.notBefore()) && !running.contains(id)) submit(id);
        });
        try {
            for (Long id : incidentRepository.findIdsWithoutTriage(CLOSED, now.minus(SWEEP_WINDOW))) {
                if (!running.contains(id) && !retries.containsKey(id)) submit(id);
            }
        } catch (Exception e) {
            log.warn("AI triage sweep failed: {}", e.getMessage());
        }
    }

    void run(Long incidentId) {
        run(incidentId, false);
    }

    @SuppressWarnings("null")
    void run(Long incidentId, boolean force) {
        IncidentEvidence evidence = assembler.assemble(incidentId).orElse(null);
        if (evidence == null || !evidence.hasContent()) return;
        // A transcript or photo description is on its way and will publish EvidenceChanged: triage the full
        // picture then instead of spending two minutes of model time on half of it.
        if (evidence.hasAnalysisInProgress()) return;
        if (!stillNeedsTriage(incidentId)) return;

        String fingerprint = evidence.fingerprint();
        if (!force && alreadyTriaged(incidentId, fingerprint)) return;

        String report = report(evidence);
        long started = System.currentTimeMillis();
        EmergencyTriage triage = client.analyze(report, language(report), "incident-" + incidentId);
        if (triage == null || triage.overallLevel() == null) return;

        if (!fingerprint.equals(assembler.assemble(incidentId).map(IncidentEvidence::fingerprint).orElse(null))) {
            log.info("Discarding stale AI triage for incident {}: evidence changed while it ran", incidentId);
            return;
        }
        String json;
        try {
            json = mapper.writeValueAsString(triage);
        } catch (Exception e) {
            log.warn("Could not serialise AI triage for incident {}: {}", incidentId, e.getMessage());
            return;
        }
        Optional<AiPriority> priority = toPriority(triage.overallLevel());
        if (write(incidentId, incident -> {
            incident.setAiTriage(json);
            incident.setAiTriageAt(Instant.now());
            incident.setAiTriageFingerprint(fingerprint);
            priority.ifPresent(p -> {
                incident.setAiPriority(p);
                if (incident.getStatus() == IncidentStatus.NEW) incident.setStatus(IncidentStatus.AI_PROCESSED);
            });
        })) {
            log.info("AI triage for incident {}: overall={}, took {} ms", incidentId, triage.overallLevel(),
                    System.currentTimeMillis() - started);
        }
    }

    /** The triage level as a queue priority. NONE (nothing found) keeps the quick priority instead of erasing it. */
    static Optional<AiPriority> toPriority(String level) {
        if (level == null) return Optional.empty();
        try {
            return Optional.of(AiPriority.valueOf(level.trim().toUpperCase()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Arabic script anywhere => Egyptian Arabic follow-up questions, else English. */
    static String language(String report) {
        return ARABIC.matcher(report).find() ? "ar-EG" : "en";
    }

    /** The caller's own words first, then the machine transcripts / descriptions, capped at the service's limit. */
    @SuppressWarnings("null")
    static String report(IncidentEvidence evidence) {
        String text = evidence.items().stream()
                .filter(IncidentEvidence.Item::settled)
                .map(i -> switch (i.kind()) {
                    case REPORTER_MESSAGE -> i.text();
                    case VOICE_NOTE -> "(voice note) " + i.text();
                    case VIDEO_AUDIO -> "(video) " + i.text();
                    case PHOTO -> "(photo) " + i.text();
                })
                .map(String::strip)
                .filter(t -> !t.isEmpty())
                .collect(Collectors.joining("\n\n"));
        return text.length() <= MAX_REPORT_CHARS ? text : text.substring(0, MAX_REPORT_CHARS);
    }

    private boolean stillNeedsTriage(Long incidentId) {
        return incidentRepository.findById(incidentId)
                .map(i -> i.getStatus() != IncidentStatus.RESOLVED && i.getStatus() != IncidentStatus.CANCELLED)
                .orElse(false);
    }

    private boolean alreadyTriaged(Long incidentId, String fingerprint) {
        return incidentRepository.findById(incidentId)
                .map(i -> i.getAiTriage() != null && fingerprint.equals(i.getAiTriageFingerprint()))
                .orElse(true);
    }

    private boolean write(Long incidentId, java.util.function.Consumer<Incident> change) {
        for (int attempt = 1; ; attempt++) {
            try {
                Boolean written = tx.execute(status -> incidentRepository.findById(incidentId).map(incident -> {
                    change.accept(incident);
                    incidentRepository.save(incident);
                    return true;
                }).orElse(false));
                if (Boolean.TRUE.equals(written)) {
                    incidentEventPublisher.notifyIncidentsChanged();
                    return true;
                }
                return false;
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt >= WRITE_ATTEMPTS) {
                    log.warn("Giving up writing AI triage for incident {} after {} version conflicts", incidentId, attempt);
                    return false;
                }
            }
        }
    }
}
