package com.railconnect.booking_service.dto;

import java.math.BigDecimal;
import java.time.Instant;

public class CancellationDto {
    private String id;
    private String bookingId;
    private String pnr;
    private String reason;
    private BigDecimal refundAmount;
    private BigDecimal cancellationFee;
    private Instant cancelledAt;

    public CancellationDto() {}

    public CancellationDto(String id, String bookingId, String pnr, String reason, BigDecimal refundAmount, BigDecimal cancellationFee, Instant cancelledAt) {
        this.id = id;
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.reason = reason;
        this.refundAmount = refundAmount;
        this.cancellationFee = cancellationFee;
        this.cancelledAt = cancelledAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getBookingId() {
        return bookingId;
    }

    public void setBookingId(String bookingId) {
        this.bookingId = bookingId;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(BigDecimal refundAmount) {
        this.refundAmount = refundAmount;
    }

    public BigDecimal getCancellationFee() {
        return cancellationFee;
    }

    public void setCancellationFee(BigDecimal cancellationFee) {
        this.cancellationFee = cancellationFee;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }
}
