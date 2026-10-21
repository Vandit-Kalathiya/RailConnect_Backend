package com.railconnect.booking_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cancellations")
@Getter
@Setter
public class Cancellation {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "booking_id", length = 36, nullable = false)
    private String bookingId;

    @Column(name = "pnr", length = 20, nullable = false)
    private String pnr;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "refund_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal refundAmount;

    @Column(name = "cancellation_fee", precision = 10, scale = 2, nullable = false)
    private BigDecimal cancellationFee;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Cancellation() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public Cancellation(String id, String bookingId, String pnr, String reason, BigDecimal refundAmount, BigDecimal cancellationFee) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.reason = reason;
        this.refundAmount = refundAmount;
        this.cancellationFee = cancellationFee;
        this.createdAt = Instant.now();
    }
}
