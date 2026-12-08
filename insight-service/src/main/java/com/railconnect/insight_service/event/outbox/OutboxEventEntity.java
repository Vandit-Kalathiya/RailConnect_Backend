package com.railconnect.insight_service.event.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A durable record of the intent to publish one domain event.
 * <p>
 * Written in the same transaction as the business change that produced it, then delivered
 * asynchronously by {@link OutboxPublisherScheduler}. This is what makes publishing crash-safe: if
 * the process dies after the business commit, the row survives and the poller publishes it on
 * restart. Fire-and-forget publishing could not offer that — the event existed only in memory.
 * <p>
 * The lifecycle is {@code PENDING → IN_PROGRESS (leased) → PUBLISHED | FAILED}. {@code IN_PROGRESS}
 * carries a lease ({@code claimedBy}/{@code claimedAt}) so a crashed poller's rows are reclaimed
 * after the lease expires rather than being stranded forever.
 */
@Entity
@Table(name = "outbox_event")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEventEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "aggregate_type", length = 60, nullable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", length = 64, nullable = false)
    private String aggregateId;

    @Column(name = "event_type", length = 60, nullable = false)
    private String eventType;

    @Column(name = "topic", length = 120, nullable = false)
    private String topic;

    /**
     * The serialised {@code EventEnvelope}, stored as JSONB.
     * <p>
     * The {@code jsonb} type is declared with {@code columnDefinition} <em>and</em>
     * {@code @JdbcTypeCode(SqlTypes.JSON)}. Without the latter, Hibernate binds the String as
     * {@code varchar} and PostgreSQL rejects the write with "column payload is of type jsonb but
     * expression is of type character varying" — which meant an outbox row could never be updated
     * to PUBLISHED, so nothing was ever delivered.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OutboxStatus status = OutboxStatus.PENDING;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "claimed_by", length = 120)
    private String claimedBy;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Records a failed delivery attempt and schedules the next one. */
    public void recordFailure(String error, Instant nextAttempt) {
        this.attempts++;
        this.lastError = error != null && error.length() > 1000 ? error.substring(0, 1000) : error;
        this.status = OutboxStatus.PENDING;
        this.claimedBy = null;
        this.claimedAt = null;
        this.nextAttemptAt = nextAttempt;
    }

    /** Marks the row delivered. */
    public void markPublished() {
        this.status = OutboxStatus.PUBLISHED;
        this.publishedAt = Instant.now();
        this.claimedBy = null;
        this.claimedAt = null;
        this.lastError = null;
    }

    /** Marks the row terminally failed; it leaves the poller's claim query. */
    public void markFailed(String error) {
        this.status = OutboxStatus.FAILED;
        this.lastError = error != null && error.length() > 1000 ? error.substring(0, 1000) : error;
        this.claimedBy = null;
        this.claimedAt = null;
    }

    /** Leases this row to a poller instance. */
    public void claim(String owner, Instant now) {
        this.status = OutboxStatus.IN_PROGRESS;
        this.claimedBy = owner;
        this.claimedAt = now;
    }
}
