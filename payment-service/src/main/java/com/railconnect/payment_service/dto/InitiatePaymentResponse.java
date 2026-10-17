package com.railconnect.payment_service.dto;

import java.math.BigDecimal;

public class InitiatePaymentResponse {
    private String paymentId;
    private String bookingId;
    private String pnr;
    private BigDecimal amount;
    private String currency;
    private String paymentGateway;
    private String gatewayOrderId;
    private String status;
    private String keyId;

    public InitiatePaymentResponse() {}

    public InitiatePaymentResponse(String paymentId, String bookingId, String pnr, BigDecimal amount, String currency, String paymentGateway, String gatewayOrderId, String status) {
        this(paymentId, bookingId, pnr, amount, currency, paymentGateway, gatewayOrderId, status, null);
    }

    public InitiatePaymentResponse(String paymentId, String bookingId, String pnr, BigDecimal amount, String currency, String paymentGateway, String gatewayOrderId, String status, String keyId) {
        this.paymentId = paymentId;
        this.bookingId = bookingId;
        this.pnr = pnr;
        this.amount = amount;
        this.currency = currency;
        this.paymentGateway = paymentGateway;
        this.gatewayOrderId = gatewayOrderId;
        this.status = status;
        this.keyId = keyId;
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

    public String getGatewayOrderId() {
        return gatewayOrderId;
    }

    public void setGatewayOrderId(String gatewayOrderId) {
        this.gatewayOrderId = gatewayOrderId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getKeyId() {
        return keyId;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }
}
