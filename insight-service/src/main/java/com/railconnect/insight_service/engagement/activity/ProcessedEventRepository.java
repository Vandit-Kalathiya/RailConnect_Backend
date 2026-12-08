package com.railconnect.insight_service.engagement.activity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEventEntity, String> {

    boolean existsByEventIdAndConsumerGroup(String eventId, String consumerGroup);

    /**
     * Retention cleanup: processed-event rows older than the cutoff are no longer needed.
     */
    @Modifying
    @Query("DELETE FROM ProcessedEventEntity p WHERE p.processedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);

    List<ProcessedEventEntity> findByConsumerGroupOrderByProcessedAtDesc(String consumerGroup);
}
