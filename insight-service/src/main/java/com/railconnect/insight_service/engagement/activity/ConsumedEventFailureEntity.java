package com.railconnect.insight_service.engagement.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A consumed event that exhausted its retries and was routed to the dead-letter topic.
 * <p>
 * Recorded separately from the outbox's {@code event_failure} because the two describe different
 * failures: that table is about <em>publishing</em>, this one about <em>consuming</em>. Without this
 * row a poison event would exist only in the DLQ topic, which an operator cannot query from the
 * application and which is easy to forget.
 */
@Entity
@Table(name = "consumed_event_failure")
@Getter
@Setter
@NoArgsConstructor
public class ConsumedEventFailureEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    /** The event id, when the payload carried one. Null for an unparseable payload. */
    @Column(name = "event_id", length = 200)
    private String eventId;

    @Column(name = "topic", length = 120, nullable = false)
    private String topic;

    @Column(name = "partition_id")
    private Integer partitionId;

    @Column(name = "offset_id")
    private Long offsetId;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    /** Set when an operator replays this failure; null means not yet replayed. */
    @Column(name = "replayed_at")
    private Instant replayedAt;

    @Column(name = "replayed_by", length = 64)
    private String replayedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public ConsumedEventFailureEntity(String eventId, String topic, Integer partitionId, Long offsetId,
                                      String errorMessage, int attempts) {
        this.id = UUID.randomUUID().toString();
        this.eventId = eventId;
        this.topic = topic;
        this.partitionId = partitionId;
        this.offsetId = offsetId;
        this.errorMessage = truncate(errorMessage);
        this.attempts = attempts;
        this.createdAt = Instant.now();
    }

    /** Marks this failure as replayed by an operator, for the audit trail. */
    public void markReplayed(String operator) {
        this.replayedAt = Instant.now();
        this.replayedBy = operator;
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }
}
