package com.najda.backend.incident.repository;

import com.najda.backend.incident.model.Incident;
import com.najda.backend.incident.model.IncidentCategory;
import com.najda.backend.incident.model.IncidentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every query that feeds a caller's trust (reports, cancellations, false-report strikes) ignores incidents raised by a
 * registered device ({@code i.deviceId IS NULL}): a kit's alarms belong to the device, and a false alarm there must never
 * put its responsible person into a cooldown for their own reports.
 */
public interface IncidentRepository extends JpaRepository<Incident, Long> {
    List<Incident> findByCitizenId(Long citizenId);

    /** The open incident a device raised for a category, if any (at most one: see uq_incidents_device_category_active). */
    Optional<Incident> findByDeviceIdAndCategoryAndStatusIn(Long deviceId, IncidentCategory category, List<IncidentStatus> statuses);

    /** The incidents a device raised that are still open, newest first. */
    List<Incident> findByDeviceIdAndStatusInOrderByCreatedAtDesc(Long deviceId, List<IncidentStatus> statuses);

    /** The incident a citizen already created for this client request id, if any (idempotent submit). */
    Optional<Incident> findByCitizenIdAndClientRequestId(Long citizenId, String clientRequestId);

    List<Incident> findByStatusInOrderByCreatedAtAsc(List<IncidentStatus> statuses);

    List<Incident> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);

    Optional<Incident> findFirstByDeviceIdOrderByCreatedAtDesc(Long deviceId);

    /** How many incidents of a device a dispatcher marked as false reports since a date. */
    long countByDeviceIdAndFalseReportTypeIsNotNullAndFalseReportMarkedAtAfter(Long deviceId, Instant since);

    /** Open incidents reported since a date that have no emergency triage yet (the triage sweep's work list). */
    @Query("select i.id from Incident i where i.aiTriage is null and i.status not in :closed and i.createdAt > :since")
    List<Long> findIdsWithoutTriage(@Param("closed") List<IncidentStatus> closed, @Param("since") Instant since);

    List<Incident> findByCategoryAndStatusInAndCreatedAtAfter(IncidentCategory category, List<IncidentStatus> statuses, Instant after);

    @Query("""
        SELECT i FROM Incident i
        WHERE i.category = :category
        AND i.status IN ('NEW','AI_PROCESSED','DISPATCHER_REVIEW')
        AND i.createdAt >= :since
        AND (6371 * acos(cos(radians(:lat)) * cos(radians(i.latitude))
             * cos(radians(i.longitude) - radians(:lng))
             + sin(radians(:lat)) * sin(radians(i.latitude)))) <= :radiusKm
        """)
    List<Incident> findPossibleDuplicates(
            @Param("category") IncidentCategory category,
            @Param("lat") double lat, @Param("lng") double lng,
            @Param("radiusKm") double radiusKm,
            @Param("since") Instant since);

        /** One row per caller who cancelled after units were dispatched -- see CallerHistoryServiceImpl. */
    interface CancellerCount {
        Long getCitizenId();
        Long getCancelledCount();
    }

    @Query("""
        SELECT COUNT(i) FROM Incident i
        WHERE i.citizen.id = :citizenId AND i.id <> :excludedId AND i.createdAt >= :since AND i.deviceId IS NULL
        """)
    long countReportsSince(@Param("citizenId") Long citizenId, @Param("excludedId") Long excludedId,
                           @Param("since") Instant since);

    @Query("""
        SELECT COUNT(i) FROM Incident i
        WHERE i.citizen.id = :citizenId AND i.id <> :excludedId
        AND i.cancellationCategory IS NOT NULL AND i.cancelledAt >= :since AND i.deviceId IS NULL
        """)
    long countCancelledSince(@Param("citizenId") Long citizenId, @Param("excludedId") Long excludedId,
                             @Param("since") Instant since);

    @Query("""
        SELECT COUNT(i) FROM Incident i
        WHERE i.citizen.id = :citizenId AND i.id <> :excludedId
        AND i.cancellationCategory IS NOT NULL AND i.cancelledAt >= :since
        AND EXISTS (SELECT m.id FROM Mission m WHERE m.incident = i)
        AND i.deviceId IS NULL
        """)
    long countCancelledAfterDispatchSince(@Param("citizenId") Long citizenId, @Param("excludedId") Long excludedId,
                                          @Param("since") Instant since);

    @Query("""
        SELECT i.citizen.id AS citizenId, COUNT(i) AS cancelledCount FROM Incident i
        WHERE i.cancellationCategory IS NOT NULL AND i.cancelledAt >= :since
        AND EXISTS (SELECT m.id FROM Mission m WHERE m.incident = i)
        AND i.deviceId IS NULL AND i.citizen IS NOT NULL
        GROUP BY i.citizen.id
        HAVING COUNT(i) >= :threshold
        ORDER BY COUNT(i) DESC
        """)
    List<CancellerCount> findFrequentCancellersAfterDispatch(@Param("since") Instant since,
                                                             @Param("threshold") long threshold);

    @Query("SELECT MAX(i.cancelledAt) FROM Incident i WHERE i.citizen.id = :citizenId AND i.cancellationCategory IS NOT NULL AND i.deviceId IS NULL")
    Instant findLastCancelledAt(@Param("citizenId") Long citizenId);

        @Query("""
        SELECT COUNT(i) FROM Incident i
        WHERE i.citizen.id = :citizenId AND i.id <> :excludedId
        AND i.falseReportType IS NOT NULL AND i.falseReportMarkedAt >= :since AND i.deviceId IS NULL
        """)
    long countFalseReportsSince(@Param("citizenId") Long citizenId, @Param("excludedId") Long excludedId,
                                @Param("since") Instant since);

    @Query("""
        SELECT DISTINCT i.citizen.id FROM Incident i
        WHERE i.falseReportType IS NOT NULL AND i.falseReportMarkedAt >= :since AND i.deviceId IS NULL
        AND i.citizen IS NOT NULL
        """)
    List<Long> findCitizenIdsWithFalseReportsSince(@Param("since") Instant since);

    @Query("""
    SELECT i.falseReportType, i.falseReportMarkedAt FROM Incident i
    WHERE i.citizen.id = :citizenId AND i.falseReportType IS NOT NULL AND i.falseReportMarkedAt >= :since
    AND i.deviceId IS NULL
    """)
    List<Object[]> findFalseReportEvents(@Param("citizenId") Long citizenId, @Param("since") Instant since);

    /** (category, when, number of missions a unit had accepted) of each cancellation since a date. */
    @Query("""
        SELECT i.cancellationCategory, i.cancelledAt,
               (SELECT COUNT(m) FROM Mission m WHERE m.incident = i AND m.acceptedAt IS NOT NULL)
        FROM Incident i
        WHERE i.citizen.id = :citizenId AND i.cancellationCategory IS NOT NULL AND i.cancelledAt >= :since
        AND i.deviceId IS NULL
        """)
    List<Object[]> findCancellationEvents(@Param("citizenId") Long citizenId, @Param("since") Instant since);

    @Query("SELECT MAX(i.createdAt) FROM Incident i WHERE i.citizen.id = :citizenId AND i.deviceId IS NULL")
    Instant findLastReportCreatedAt(@Param("citizenId") Long citizenId);

    /** Locks the row for the rest of the transaction, so two dispatchers can never take the same incident. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Incident i WHERE i.id = :id")
    Optional<Incident> findByIdForUpdate(@Param("id") Long id);

    interface OwnedIncident {
        Long getIncidentId();
        Long getOwnerId();
    }

    @Query("""
        SELECT i.id AS incidentId, i.owner.id AS ownerId FROM Incident i
        WHERE i.owner IS NOT NULL AND i.status NOT IN ('RESOLVED','CANCELLED')
        """)
    List<OwnedIncident> findOpenOwned();

    /** A phone report this dispatcher already created with the same request id. */
    Optional<Incident> findByReportedByIdAndClientRequestId(Long reportedById, String clientRequestId);
}