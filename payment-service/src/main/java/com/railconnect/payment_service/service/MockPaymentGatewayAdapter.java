package com.railconnect.payment_service.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGatewayAdapter implements PaymentGatewayAdapter {

    @Override
    public String createOrder(String paymentId, BigDecimal amount, String currency) {
        return "order_mock_" + UUID.randomUUID().toString().substring(0, 12);
    }

    @Override
    public boolean verifyPaymentSignature(String paymentId, String gatewayPaymentId, String signature) {
        // In mock sandbox, accept valid mock signatures or non-empty payments
        return gatewayPaymentId != null && !gatewayPaymentId.isBlank();
    }

    @Override
    public String processRefund(String gatewayPaymentId, BigDecimal amount, String reason) {
        return "rfnd_mock_" + UUID.randomUUID().toString().substring(0, 12);
    }
}
