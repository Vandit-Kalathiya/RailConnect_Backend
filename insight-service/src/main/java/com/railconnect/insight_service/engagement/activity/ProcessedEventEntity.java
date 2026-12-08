package com.railconnect.insight_service.engagement.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A record that one consumer group has processed one event.
 * <p>
 * Lives in PostgreSQL rather than Redis so it can commit in the <em>same transaction</em> as the
 * projection writes it guards. Redis could not offer that: a crash between committing the projection
 * and marking the event (or the reverse) either duplicated or dropped the work, and no retry policy
 * can reconcile two stores that cannot commit together.
 */
@Entity
@Table(name = "processed_event")
@Getter
@Setter
@NoArgsConstructor
public class ProcessedEventEntity {

    /** The event's own id when supplied, otherwise {@code topic:partition:offset}. */
    @Id
    @Column(name = "event_id", length = 200, nullable = false)
    private String eventId;

    @Column(name = "topic", length = 120, nullable = false)
    private String topic;

    @Column(name = "event_type", length = 60)
    private String eventType;

    /** Consumer group, so two groups can each process the same event without colliding. */
    @Column(name = "consumer_group", length = 120, nullable = false)
    private String consumerGroup;

    @Column(name = "partition_id")
    private Integer partitionId;

    @Column(name = "offset_id")
    private Long offsetId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt = Instant.now();

    public ProcessedEventEntity(String eventId, String topic, String eventType,
                                String consumerGroup, Integer partitionId, Long offsetId) {
        this.eventId = eventId;
        this.topic = topic;
        this.eventType = eventType;
        this.consumerGroup = consumerGroup;
        this.partitionId = partitionId;
        this.offsetId = offsetId;
        this.processedAt = Instant.now();
    }
}
