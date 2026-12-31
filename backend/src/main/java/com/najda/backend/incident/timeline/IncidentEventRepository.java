package com.najda.backend.incident.timeline;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidentEventRepository extends JpaRepository<IncidentEvent, Long> {

    @Query("select e from IncidentEvent e left join fetch e.actor where e.incident.id = :incidentId order by e.id")
    List<IncidentEvent> findTimeline(@Param("incidentId") Long incidentId);
}
