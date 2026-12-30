package com.najda.backend.incident.ownership;

import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.service.IncidentEventPublisher;
import com.najda.backend.incident.timeline.IncidentEventType;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.support.MovableClock;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IncidentOwnershipTest {

    private final MovableClock clock = new MovableClock();
    private final IncidentRepository incidents = mock(IncidentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final IncidentTimeline timeline = mock(IncidentTimeline.class);
    private final IncidentEventPublisher liveUpdates = mock(IncidentEventPublisher.class);
    private final NotificationPublisher notifications = mock(NotificationPublisher.class);
    private final DispatcherPresence presence = new DispatcherPresence(clock);
    private final IncidentOwnership ownership =
            new IncidentOwnership(incidents, users, timeline, liveUpdates, notifications, presence, clock);

    private final User sara = user(1, "DISPATCHER");
    private final User omar = user(2, "DISPATCHER");
    private final Incident incident = new Incident();

    @BeforeEach
    void anOpenIncident() {
        incident.setId(7L);
        incident.setStatus(IncidentStatus.NEW);
        when(incidents.findByIdForUpdate(7L)).thenReturn(Optional.of(incident));
        when(users.findById(1L)).thenReturn(Optional.of(sara));
        when(users.findById(2L)).thenReturn(Optional.of(omar));
    }

    @Test
    void onlyTheFirstDispatcherGetsIt() {
        ownership.take(7L, sara);
        ConflictException refused = assertThrows(ConflictException.class, () -> ownership.take(7L, omar));

        assertEquals(sara, incident.getOwner());
        assertTrue(refused.getMessage().startsWith("User 1 is handling this incident"));
        verify(timeline).record(incident, IncidentEventType.TAKEN, sara);
        verify(liveUpdates).notifyIncidentsChanged();
    }

    @Test
    void actingOnAnIncidentNobodyHandlesTakesIt() {
        ownership.requireOwner(incident, 1L);
        assertEquals(sara, incident.getOwner());
        assertThrows(ConflictException.class, () -> ownership.requireOwner(incident, 2L));
    }

    @Test
    void takingOverIsRecordedAndThePreviousOwnerIsTold() {
        ownership.take(7L, sara);
        ownership.takeOver(7L, omar, " Sara is on another call ");

        assertEquals(omar, incident.getOwner());
        verify(timeline).record(eq(incident), eq(IncidentEventType.TAKEN_OVER), eq(omar),
                eq(Map.of("from", "User 1", "reason", "Sara is on another call")));
        verify(notifications).incidentTakenOver(incident, sara, omar);
    }

    @Test
    void onlyTheOwnerCanGiveItBack() {
        ownership.take(7L, sara);
        assertThrows(ConflictException.class, () -> ownership.release(7L, omar));
        ownership.release(7L, sara);
        assertNull(incident.getOwner());
        assertNull(incident.getOwnedSince());
    }

    @Test
    void anIncidentReturnsToTheQueueWhenItsDispatcherGoesOffline() {
        ownership.take(7L, sara);
        clock.advance(DispatcherPresence.OFFLINE_AFTER.plusSeconds(1));
        ownership.releaseAbandoned(7L);

        assertNull(incident.getOwner());
        verify(notifications).incidentUnattended(incident, sara);
    }

    @Test
    void aDispatcherWhoIsStillThereKeepsTheirIncident() {
        ownership.take(7L, sara);
        for (int i = 0; i < 10; i++) {
            clock.advance(Duration.ofSeconds(20));
            presence.seen(sara);
        }
        ownership.releaseAbandoned(7L);
        assertEquals(sara, incident.getOwner());
        verify(notifications, never()).incidentUnattended(any(), any());
    }

    @Test
    void aClosedIncidentCannotBeTakenButCanStillBeReclassified() {
        incident.setStatus(IncidentStatus.RESOLVED);
        assertThrows(ConflictException.class, () -> ownership.take(7L, sara));
        assertDoesNotThrow(() -> ownership.requireOwner(incident, 1L));
        assertNull(incident.getOwner());
    }

    @Test
    void afterARestartEveryConsoleGetsTimeToReportBeforeAnyoneIsCalledAbsent() {
        assertTrue(presence.isOnline(99L));
        clock.advance(DispatcherPresence.OFFLINE_AFTER);
        assertEquals(false, presence.isOnline(99L));
    }

    @Test
    void theOnlineListDropsWhoeverStoppedReporting() {
        presence.seen(sara);
        clock.advance(Duration.ofSeconds(60));
        presence.seen(omar);
        assertEquals(2, presence.online().size());
        clock.advance(Duration.ofSeconds(30));
        assertEquals(List.of(new DispatcherPresence.OnlineDispatcher(2L, "User 2")), presence.online());
        presence.left(2L);
        assertEquals(List.of(), presence.online());
    }
}
