package com.railconnect.insight_service.journey.timeline;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TimelineCursorRepository extends JpaRepository<TimelineCursorEntity, String> {
}
