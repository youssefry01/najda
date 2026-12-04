package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.MissionStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeviceStatusMapperTest {

    @Test
    void anIncidentNobodyHasPickedUpIsReceived() {
        assertEquals("RECEIVED", DeviceStatusMapper.state(IncidentStatus.NEW, List.of()));
        assertEquals("RECEIVED", DeviceStatusMapper.state(IncidentStatus.AI_PROCESSED, List.of()));
        assertEquals("RECEIVED", DeviceStatusMapper.state(IncidentStatus.DISPATCHER_REVIEW, List.of()));
    }

    @Test
    void aMissionOfferedToAUnitMeansAUnitIsAssigned() {
        assertEquals("UNIT_ASSIGNED", DeviceStatusMapper.state(IncidentStatus.ASSIGNED, List.of(MissionStatus.OFFERED)));
        assertEquals("UNIT_ASSIGNED", DeviceStatusMapper.state(IncidentStatus.ASSIGNED, List.of()));
    }

    @Test
    void anAcceptedOrMovingMissionIsEnRoute() {
        assertEquals("UNIT_EN_ROUTE", DeviceStatusMapper.state(IncidentStatus.IN_PROGRESS, List.of(MissionStatus.ACCEPTED)));
        assertEquals("UNIT_EN_ROUTE", DeviceStatusMapper.state(IncidentStatus.IN_PROGRESS, List.of(MissionStatus.EN_ROUTE)));
    }

    @Test
    void aUnitOnSceneIsArrivedEvenIfAnotherIsStillOnTheWay() {
        assertEquals("UNIT_ARRIVED", DeviceStatusMapper.state(IncidentStatus.IN_PROGRESS,
                List.of(MissionStatus.EN_ROUTE, MissionStatus.ARRIVED)));
        assertEquals("UNIT_ARRIVED", DeviceStatusMapper.state(IncidentStatus.IN_PROGRESS, List.of(MissionStatus.COMPLETED)));
    }

    @Test
    void aClosedIncidentIsClosedOrCancelledWhateverItsMissions() {
        assertEquals("CLOSED", DeviceStatusMapper.state(IncidentStatus.RESOLVED, List.of(MissionStatus.ARRIVED)));
        assertEquals("CANCELLED", DeviceStatusMapper.state(IncidentStatus.CANCELLED, List.of(MissionStatus.EN_ROUTE)));
    }

    @Test
    void knowsWhichStatusesAreOpen() {
        assertTrue(DeviceStatusMapper.isOpen(IncidentStatus.NEW));
        assertTrue(DeviceStatusMapper.isOpen(IncidentStatus.IN_PROGRESS));
        assertFalse(DeviceStatusMapper.isOpen(IncidentStatus.RESOLVED));
        assertFalse(DeviceStatusMapper.isOpen(IncidentStatus.CANCELLED));
    }
}