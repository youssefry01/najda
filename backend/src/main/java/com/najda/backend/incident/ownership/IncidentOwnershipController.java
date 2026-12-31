package com.najda.backend.incident.ownership;

import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.user.model.User;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** How a room of dispatchers shares the work: who handles what, who is online, and what happened to an incident. */
@RestController
@PreAuthorize("hasAnyRole('DISPATCHER','ADMIN','SUPER_ADMIN')")
public class IncidentOwnershipController {

    private final IncidentOwnership ownership;
    private final IncidentTimeline timeline;
    private final DispatcherPresence presence;

    public IncidentOwnershipController(IncidentOwnership ownership, IncidentTimeline timeline, DispatcherPresence presence) {
        this.ownership = ownership;
        this.timeline = timeline;
        this.presence = presence;
    }

    @PostMapping("/api/incidents/{incidentId}/take")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void take(@AuthenticationPrincipal User dispatcher, @PathVariable Long incidentId) {
        ownership.take(incidentId, dispatcher);
    }

    @PostMapping("/api/incidents/{incidentId}/take-over")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void takeOver(@AuthenticationPrincipal User dispatcher, @PathVariable Long incidentId,
                         @Valid @RequestBody TakeOverRequest request) {
        ownership.takeOver(incidentId, dispatcher, request.reason());
    }

    @PostMapping("/api/incidents/{incidentId}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@AuthenticationPrincipal User dispatcher, @PathVariable Long incidentId) {
        ownership.release(incidentId, dispatcher);
    }

    @GetMapping("/api/incidents/{incidentId}/timeline")
    public List<IncidentTimeline.Entry> timeline(@PathVariable Long incidentId) {
        return timeline.read(incidentId);
    }

    /** "My console is open." Answers with every dispatcher whose console is. */
    @PutMapping("/api/dispatchers/online")
    public List<DispatcherPresence.OnlineDispatcher> reportOnline(@AuthenticationPrincipal User dispatcher) {
        presence.seen(dispatcher);
        return presence.online();
    }

    /** Signing out: incidents still held go back to the queue at the next check instead of after the usual wait. */
    @DeleteMapping("/api/dispatchers/online")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportOffline(@AuthenticationPrincipal User dispatcher) {
        presence.left(dispatcher.getId());
    }
}
