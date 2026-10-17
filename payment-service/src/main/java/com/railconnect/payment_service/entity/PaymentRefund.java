package com.railconnect.payment_service.entity;

import com.railconnect.payment_service.domain.RefundStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Individual refund request entity.
 *
 * A single PaymentTransaction can have multiple PaymentRefund records (partial refunds).
 * Transaction.refundedAmount is ONLY incremented when a refund reaches REFUND_COMPLETED.
 * The parent transaction status derives from the running total, never from the refund request itself.
 */
@Entity
@Table(name = "payment_refunds")
public class PaymentRefund {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", nullable = false)
    private PaymentTransaction transaction;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 30, nullable = false)
    private RefundStatus status;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "provider_refund_id", length = 200, unique = true)
    private String providerRefundId;

    @Column(name = "idempotency_key", length = 200, unique = true)
    private String idempotencyKey;

    /** Actor that initiated this refund: SYSTEM_WEBHOOK_CONSUMER | BOOKING_SERVICE | ADMIN:<userId> */
    @Column(name = "actor", length = 200)
    private String actor;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public PaymentRefund() {
        this.id = UUID.randomUUID().toString();
        this.requestedAt = Instant.now();
    }

    // Getters and setters

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public PaymentTransaction getTransaction() { return transaction; }
    public void setTransaction(PaymentTransaction transaction) { this.transaction = transaction; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public RefundStatus getStatus() { return status; }
    public void setStatus(RefundStatus status) { this.status = status; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getProviderRefundId() { return providerRefundId; }
    public void setProviderRefundId(String providerRefundId) { this.providerRefundId = providerRefundId; }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }

    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }

    public Instant getRequestedAt() { return requestedAt; }
    public void setRequestedAt(Instant requestedAt) { this.requestedAt = requestedAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    public String getTransactionId() { return transaction != null ? transaction.getId() : null; }
    public Instant getCreatedAt() { return requestedAt; }
    public String getCurrency() { return transaction != null ? transaction.getCurrency() : "INR"; }
}
