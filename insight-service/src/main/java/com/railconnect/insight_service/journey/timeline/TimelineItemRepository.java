package com.railconnect.insight_service.journey.timeline;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TimelineItemRepository extends JpaRepository<TimelineItemEntity, String> {

    /** All milestones for a journey, in display order. */
    List<TimelineItemEntity> findByJourneyIdOrderByOccurredAtAscMilestoneAsc(String journeyId);

    Optional<TimelineItemEntity> findByJourneyIdAndMilestone(String journeyId, TimelineMilestone milestone);

    /** Removes a journey's projection so it can be rebuilt from source. */
    void deleteByJourneyId(String journeyId);

    long countByJourneyId(String journeyId);
}
