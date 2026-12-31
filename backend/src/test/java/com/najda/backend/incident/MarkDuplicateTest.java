package com.najda.backend.incident;

import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.ownership.IncidentOwnership;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.incident.service.IncidentEventPublisher;
import com.najda.backend.incident.service.IncidentMapper;
import com.najda.backend.incident.service.IncidentServiceImpl;
import com.najda.backend.incident.service.MissionService;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MarkDuplicateTest {

    @Mock private IncidentRepository incidents;
    @Mock private MissionRepository missions;
    @Mock private UserRepository users;
    @Mock private MissionService missionService;
    @Mock private IncidentEventPublisher liveUpdates;
    @Mock private NotificationPublisher notifications;
    @Mock private IncidentMapper mapper;
    @Mock private IncidentOwnership ownership;
    @Mock private IncidentTimeline timeline;
    @InjectMocks private IncidentServiceImpl service;

    private final User dispatcher = user(9, "DISPATCHER");
    private final Incident original = incident(1, IncidentStatus.ASSIGNED);
    private final Incident duplicate = incident(2, IncidentStatus.ASSIGNED);

    @BeforeEach
    void setUp() {
        lenient().when(users.findById(9L)).thenReturn(Optional.of(dispatcher));
        lenient().when(incidents.findById(1L)).thenReturn(Optional.of(original));
        lenient().when(incidents.findById(2L)).thenReturn(Optional.of(duplicate));
        lenient().when(incidents.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void theUnitsSentToTheDuplicateAreStoodDown() {
        service.markDuplicate(9L, 2L, 1L);

        verify(missionService).cancelOpenMissionsForIncident(2L);
        verify(liveUpdates).notifyIncidentsChanged();
        assertEquals(IncidentStatus.CANCELLED, duplicate.getStatus());
        assertEquals(dispatcher, duplicate.getCancelledBy());
    }

    @Test
    void refusedWhileAnotherDispatcherHandlesIt() {
        doThrow(new ConflictException("Sara is handling this incident")).when(ownership).requireOwner(duplicate, 9L);
        assertThrows(ConflictException.class, () -> service.markDuplicate(9L, 2L, 1L));
        assertEquals(IncidentStatus.ASSIGNED, duplicate.getStatus());
    }

    @Test
    void refusedOnceAUnitIsOnScene() {
        Mission arrived = new Mission();
        arrived.setStatus(MissionStatus.ARRIVED);
        lenient().when(missions.findByIncidentId(2L)).thenReturn(List.of(arrived));

        assertThrows(ConflictException.class, () -> service.markDuplicate(9L, 2L, 1L));
        verify(missionService, never()).cancelOpenMissionsForIncident(any());
    }

    @Test
    void refusedWhenTheOriginalIsItselfCancelledOrMissing() {
        original.setStatus(IncidentStatus.CANCELLED);
        assertThrows(ConflictException.class, () -> service.markDuplicate(9L, 2L, 1L));
        assertThrows(IllegalArgumentException.class, () -> service.markDuplicate(9L, 2L, null));
        assertThrows(IllegalArgumentException.class, () -> service.markDuplicate(9L, 2L, 2L));
    }

    private static Incident incident(long id, IncidentStatus status) {
        Incident incident = new Incident();
        incident.setId(id);
        incident.setCitizen(user(100 + id, "CITIZEN"));
        incident.setStatus(status);
        return incident;
    }
}
