package com.railconnect.insight_service.event.outbox;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, String> {

    /**
     * Atomically claims a batch of due rows for one poller instance.
     * <p>
     * The {@code SELECT ... FOR UPDATE SKIP LOCKED} subquery is what makes this safe with more than
     * one instance: a row locked by another poller is skipped rather than waited on, so instances
     * never publish the same event twice and never block each other. A plain "select then update"
     * would race and duplicate deliveries.
     * <p>
     * Rows stuck in {@code IN_PROGRESS} whose lease has expired are reclaimed, so a crashed poller
     * does not strand its batch forever.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE outbox_event
               SET status = 'IN_PROGRESS',
                   claimed_by = :owner,
                   claimed_at = :now
             WHERE id IN (
                   SELECT id FROM outbox_event
                    WHERE (status = 'PENDING' AND next_attempt_at <= :now)
                       OR (status = 'IN_PROGRESS' AND claimed_at < :leaseCutoff)
                    ORDER BY next_attempt_at ASC, created_at ASC
                    LIMIT :batchSize
                    FOR UPDATE SKIP LOCKED
             )
            """, nativeQuery = true)
    int claimBatch(@Param("owner") String owner,
                   @Param("now") Instant now,
                   @Param("leaseCutoff") Instant leaseCutoff,
                   @Param("batchSize") int batchSize);

    /** Rows currently leased by one owner, in claim order. */
    List<OutboxEventEntity> findByStatusAndClaimedByOrderByCreatedAtAsc(OutboxStatus status, String claimedBy);

    /** Backlog size, for the health/metrics surface. */
    long countByStatus(OutboxStatus status);

    /** Oldest pending row's creation time, so an operator can see how far behind delivery is. */
    @Query("SELECT MIN(o.createdAt) FROM OutboxEventEntity o WHERE o.status = :status")
    Instant findOldestCreatedAtByStatus(@Param("status") OutboxStatus status);

    /** Terminal failures, newest first, for operator inspection. */
    List<OutboxEventEntity> findByStatusOrderByCreatedAtDesc(OutboxStatus status, Pageable pageable);

    /** Failed events for one topic, oldest first, so a replay preserves original order. */
    List<OutboxEventEntity> findByStatusAndTopicOrderByCreatedAtAsc(OutboxStatus status, String topic, Pageable pageable);

    /** Failed events created within a window, oldest first. */
    @Query("SELECT o FROM OutboxEventEntity o WHERE o.status = 'FAILED' "
            + "AND o.createdAt >= :from AND o.createdAt <= :to ORDER BY o.createdAt ASC")
    List<OutboxEventEntity> findFailedBetween(@Param("from") Instant from,
                                              @Param("to") Instant to,
                                              Pageable pageable);

    /** Failed event count per topic, for the operational summary. */
    @Query("SELECT o.topic, COUNT(o) FROM OutboxEventEntity o WHERE o.status = 'FAILED' GROUP BY o.topic")
    List<Object[]> countFailedByTopic();
}
