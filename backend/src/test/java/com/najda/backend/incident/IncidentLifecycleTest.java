package com.najda.backend.incident;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.Mission;
import com.najda.backend.incident.model.MissionStatus;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.repository.MissionRepository;
import com.najda.backend.incident.service.IncidentLifecycle;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IncidentLifecycleTest {

    private final MissionRepository missions = mock(MissionRepository.class);
    private final NotificationPublisher notifications = mock(NotificationPublisher.class);
    private final IncidentLifecycle lifecycle =
            new IncidentLifecycle(missions, mock(IncidentRepository.class), notifications, mock(IncidentTimeline.class));

    private final Incident incident = new Incident();
    private final List<Mission> onIncident = new ArrayList<>();

    @BeforeEach
    void anAssignedIncident() {
        incident.setId(1L);
        incident.setStatus(IncidentStatus.ASSIGNED);
        when(missions.findByIncidentId(1L)).thenReturn(onIncident);
    }

    @Test
    void whenTheOnlyUnitRefusesTheIncidentReturnsToTheQueue() {
        lifecycle.afterMissionStoodDown(mission(MissionStatus.REJECTED));
        assertEquals(IncidentStatus.DISPATCHER_REVIEW, incident.getStatus());
    }

    @Test
    void whenOneOfTwoUnitsRefusesTheOtherKeepsTheIncident() {
        mission(MissionStatus.EN_ROUTE);
        lifecycle.afterMissionStoodDown(mission(MissionStatus.REJECTED));
        assertEquals(IncidentStatus.ASSIGNED, incident.getStatus());
    }

    @Test
    void anEarlierRefusalDoesNotStopTheIncidentFromBeingResolved() {
        mission(MissionStatus.REJECTED);
        mission(MissionStatus.CANCELLED);
        lifecycle.afterMissionCompleted(mission(MissionStatus.COMPLETED));
        assertEquals(IncidentStatus.RESOLVED, incident.getStatus());
        verify(notifications).incidentResolved(incident);
    }

    @Test
    void theIncidentStaysOpenWhileAnotherUnitIsStillWorking() {
        mission(MissionStatus.ARRIVED);
        lifecycle.afterMissionCompleted(mission(MissionStatus.COMPLETED));
        assertEquals(IncidentStatus.ASSIGNED, incident.getStatus());
        verify(notifications, never()).incidentResolved(incident);
    }

    @Test
    void standingAUnitDownNeverReopensAClosedIncident() {
        incident.setStatus(IncidentStatus.CANCELLED);
        lifecycle.afterMissionStoodDown(mission(MissionStatus.CANCELLED));
        assertEquals(IncidentStatus.CANCELLED, incident.getStatus());
    }

    private Mission mission(MissionStatus status) {
        Mission mission = new Mission();
        mission.setId(onIncident.size() + 1L);
        mission.setIncident(incident);
        mission.setStatus(status);
        onIncident.add(mission);
        return mission;
    }
}
