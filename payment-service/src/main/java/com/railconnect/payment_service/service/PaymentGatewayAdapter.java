package com.railconnect.payment_service.service;

import java.math.BigDecimal;

public interface PaymentGatewayAdapter {
    String createOrder(String paymentId, BigDecimal amount, String currency);
    boolean verifyPaymentSignature(String paymentId, String gatewayPaymentId, String signature);
    String processRefund(String gatewayPaymentId, BigDecimal amount, String reason);
}
