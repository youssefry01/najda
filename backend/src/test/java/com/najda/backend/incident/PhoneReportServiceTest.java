package com.najda.backend.incident;

import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.najda.backend.exceptions.ConflictException;
import com.najda.backend.exceptions.InvalidLocationException;
import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.NearbyIncidentResponse;
import com.najda.backend.incident.dto.PhoneReportRequest;
import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.IncidentSource;
import com.najda.backend.incident.model.IncidentStatus;
import com.najda.backend.incident.model.LocationSource;
import com.najda.backend.incident.model.ReportedFor;
import com.najda.backend.incident.ownership.IncidentOwnership;
import com.najda.backend.incident.repository.IncidentMediaRepository;
import com.najda.backend.incident.repository.IncidentRepository;
import com.najda.backend.incident.service.CallerContactServiceImpl;
import com.najda.backend.incident.service.IncidentEventPublisher;
import com.najda.backend.incident.service.IncidentLocationPolicy;
import com.najda.backend.incident.service.IncidentMapper;
import com.najda.backend.incident.service.PhoneReportService;
import com.najda.backend.incident.service.ReverseGeocodingService;
import com.najda.backend.incident.timeline.IncidentTimeline;
import com.najda.backend.notification.service.NotificationPublisher;
import com.najda.backend.user.model.User;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PhoneReportServiceTest {

    @Mock private IncidentRepository incidents;
    @Mock private IncidentMediaRepository media;
    @Mock private IncidentLocationPolicy locationPolicy;
    @Mock private ReverseGeocodingService geocoding;
    @Mock private IncidentMapper mapper;
    @Mock private IncidentEventPublisher liveUpdates;
    @Mock private NotificationPublisher notifications;
    @Mock private ApplicationEventPublisher events;
    @Mock private IncidentOwnership ownership;
    @Mock private IncidentTimeline timeline;
    @InjectMocks private PhoneReportService service;

    private final User dispatcher = user(5, "DISPATCHER");

    @Test
    void aPhoneReportBelongsToNoCitizenAndToTheDispatcherWhoTookIt() {
        service.create(dispatcher, report("+20223456789"));

        ArgumentCaptor<Incident> saved = ArgumentCaptor.forClass(Incident.class);
        verify(incidents).save(saved.capture());
        Incident incident = saved.getValue();
        assertNull(incident.getCitizen());
        assertEquals(dispatcher, incident.getReportedBy());
        assertEquals(IncidentSource.PHONE_CALL, incident.getSource());
        assertEquals(LocationSource.DISPATCHER_PIN, incident.getLocationSource());
        assertEquals(ReportedFor.OTHER, incident.getReportedFor());
        assertFalse(incident.isShareMedicalProfile());
        verify(ownership).requireOwner(incident, 5L);
        verify(notifications).incidentSubmitted(incident);
        verify(liveUpdates).notifyIncidentsChanged();
    }

    @Test
    void aDoubleClickCreatesOneReport() {
        Incident earlier = new Incident();
        when(incidents.findByReportedByIdAndClientRequestId(5L, "request-1")).thenReturn(Optional.of(earlier));
        when(mapper.toResponse(earlier)).thenReturn(mock(IncidentResponse.class));
        service.create(dispatcher, report(null));
        verify(incidents, never()).save(any());
        verify(notifications, never()).incidentSubmitted(any());
    }

    @Test
    void aPlaceOutsideEgyptIsRefused() {
        doThrow(new InvalidLocationException("outside")).when(locationPolicy).requireInEgypt(anyDouble(), anyDouble());
        assertThrows(InvalidLocationException.class, () -> service.create(dispatcher, report(null)));
        verify(incidents, never()).save(any());
    }

    @Test
    void onlyOpenPhoneReportsCanBeCorrected() {
        Incident fromApp = new Incident();
        lenient().when(incidents.findById(1L)).thenReturn(Optional.of(fromApp));
        assertThrows(ConflictException.class, () -> service.update(dispatcher, 1L, report(null)));

        Incident closed = new Incident();
        closed.setSource(IncidentSource.PHONE_CALL);
        closed.setStatus(IncidentStatus.RESOLVED);
        when(incidents.findById(2L)).thenReturn(Optional.of(closed));
        assertThrows(ConflictException.class, () -> service.update(dispatcher, 2L, report(null)));
    }

    @Test
    void nearbyListsOpenIncidentsWithinAKilometreClosestFirst() {
        when(incidents.findByStatusInOrderByCreatedAtAsc(any())).thenReturn(List.of(
                at(1, 30.0500, 31.2400), at(2, 30.0481, 31.2381), at(3, 30.2000, 31.4000)));

        List<Long> found = service.nearby(30.0480, 31.2380).stream().map(NearbyIncidentResponse::id).toList();
        assertEquals(List.of(2L, 1L), found);
    }

    @Test
    void dispatchCanCallBackTheNumberTheCallCameFrom() {
        Incident incident = at(1, 30, 31);
        incident.setCallerPhone("0223456789");
        when(incidents.findById(1L)).thenReturn(Optional.of(incident));
        assertEquals("0223456789", new CallerContactServiceImpl(incidents).getForIncident(1L).phone());
    }

    @Test
    void theRequestAcceptsLandlinesAndHiddenNumbersButNotNonsense() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertTrue(validator.validate(report("0223456789")).isEmpty());
        assertTrue(validator.validate(report("+201012345678")).isEmpty());
        assertTrue(validator.validate(report(null)).isEmpty());
        assertFalse(validator.validate(report("call me")).isEmpty());
        assertFalse(validator.validate(new PhoneReportRequest(
                null, " ", null, null, null, null, null, -1, "x")).isEmpty());
    }

    private static PhoneReportRequest report(String phone) {
        return new PhoneReportRequest(IncidentCategory.FIRE, "Smoke from the third floor", "Mona", phone,
                30.0480, 31.2380, "12 Tahrir St", 2, "request-1");
    }

    private static Incident at(long id, double latitude, double longitude) {
        Incident incident = new Incident();
        incident.setId(id);
        incident.setLatitude(latitude);
        incident.setLongitude(longitude);
        return incident;
    }
}
