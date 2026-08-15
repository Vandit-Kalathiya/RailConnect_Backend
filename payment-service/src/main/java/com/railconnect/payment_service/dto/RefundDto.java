package com.railconnect.payment_service.dto;

import java.math.BigDecimal;
import java.time.Instant;

public class RefundDto {
    private String id;
    private String paymentId;
    private String bookingId;
    private String pnr;
    private BigDecimal amount;
    private String gatewayRefundId;
    private String reason;
    private String status;
    private Instant createdAt;

    public RefundDto() {}

    public RefundDto(String id, String paymentId, String bookingId, String pnr, BigDecimal amount, String gatewayRefundId, String reason, String status, Instant createdAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.amount = amount;
        this.gatewayRefundId = gatewayRefundId;
        this.reason = reason;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(String paymentId) {
        this.paymentId = paymentId;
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

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getGatewayRefundId() {
        return gatewayRefundId;
    }

    public void setGatewayRefundId(String gatewayRefundId) {
        this.gatewayRefundId = gatewayRefundId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
