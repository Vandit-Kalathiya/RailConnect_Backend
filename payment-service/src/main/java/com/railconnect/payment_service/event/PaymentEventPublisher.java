package com.railconnect.payment_service.event;

public interface PaymentEventPublisher {
    void publishPaymentInitiated(String paymentId, Object payload);
    void publishPaymentSucceeded(String pnr, Object payload);
    void publishPaymentFailed(String pnr, Object payload);
    void publishRefundInitiated(String refundId, Object payload);
    void publishRefundCompleted(String refundId, Object payload);
}
