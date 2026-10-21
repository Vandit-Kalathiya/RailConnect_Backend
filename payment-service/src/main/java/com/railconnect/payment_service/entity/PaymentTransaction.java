package com.railconnect.payment_service.entity;

import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Core payment ledger entity.
 *
 * Key design invariants (enforced by both application logic and DB constraints):
 * - 0 <= refundedAmount <= capturedAmount <= amount
 * - Status transitions only via PaymentStateMachine
 * - Version provides optimistic locking for concurrent refund/webhook races
 * - Provider-specific identifiers (orderId, intentId) normalized to providerTransactionId
 */
@Entity
@Table(name = "payment_transactions")
@Getter
@Setter
public class PaymentTransaction {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "booking_id", length = 36, nullable = false)
    private String bookingId;

    @Column(name = "pnr", length = 20)
    private String pnr;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "provider", length = 30, nullable = false)
    private String provider;

    @Column(name = "provider_transaction_id", length = 200, unique = true)
    private String providerTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 30, nullable = false)
    private PaymentStatus status;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "captured_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal capturedAmount = BigDecimal.ZERO;

    @Column(name = "refunded_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @Column(name = "currency", length = 10, nullable = false)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method_type", length = 30)
    private PaymentMethodType paymentMethodType;

    @Column(name = "idempotency_key", length = 200, unique = true)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version = 0;

    public PaymentTransaction() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public void setCapturedAmount(BigDecimal capturedAmount) {
        this.capturedAmount = capturedAmount;
        this.updatedAt = Instant.now();
    }

    public void setRefundedAmount(BigDecimal refundedAmount) {
        this.refundedAmount = refundedAmount;
        this.updatedAt = Instant.now();
    }

    public PaymentMethodType getPaymentMethod() {
        return paymentMethodType;
    }

    /**
     * Returns remaining refundable amount.
     * CAPTURED - already REFUND_COMPLETED amounts.
     */
    public BigDecimal remainingRefundable() {
        return capturedAmount.subtract(refundedAmount);
    }
}
