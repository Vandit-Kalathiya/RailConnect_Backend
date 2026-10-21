package com.railconnect.payment_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Transactional outbox for reliable Kafka event publishing.
 *
 * Financial state change + outbox event insertion happen in a SINGLE DB transaction.
 * A background scheduler reads unpublished events and publishes to Kafka.
 * This eliminates the dual-write problem: Kafka unavailability never loses
 * a committed financial state transition's corresponding domain event.
 */
@Entity
@Table(name = "payment_outbox")
@Getter
@Setter
public class PaymentOutbox {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "aggregate_type", length = 50, nullable = false)
    private String aggregateType;   // "PaymentTransaction" | "PaymentRefund"

    @Column(name = "aggregate_id", length = 36, nullable = false)
    private String aggregateId;

    @Column(name = "event_type", length = 100, nullable = false)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    public PaymentOutbox() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public boolean isPublished() { return publishedAt != null; }
}
