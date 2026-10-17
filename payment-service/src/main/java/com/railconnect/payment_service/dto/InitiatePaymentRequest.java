package com.railconnect.payment_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public class InitiatePaymentRequest {

    @NotBlank(message = "Booking ID is required")
    private String bookingId;

    @NotBlank(message = "PNR is required")
    private String pnr;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be positive")
    private BigDecimal amount;

    private String currency = "INR";

    @NotBlank(message = "Payment gateway is required (RAZORPAY, CASHFREE, MOCK)")
    private String paymentGateway;

    private String idempotencyKey;

    public InitiatePaymentRequest() {}

    public InitiatePaymentRequest(String bookingId, String pnr, BigDecimal amount, String currency, String paymentGateway, String idempotencyKey) {
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.amount = amount;
        this.currency = currency != null ? currency : "INR";
        this.paymentGateway = paymentGateway;
        this.idempotencyKey = idempotencyKey;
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

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getPaymentGateway() {
        return paymentGateway;
    }

    public void setPaymentGateway(String paymentGateway) {
        this.paymentGateway = paymentGateway;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }
}
