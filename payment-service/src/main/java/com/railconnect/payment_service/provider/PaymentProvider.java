package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentProviderType;

import java.util.Map;

/**
 * Standard contract implemented by all payment provider adapters (e.g., Razorpay, Cashfree).
 * External provider details are fully contained within each adapter.
 */
public interface PaymentProvider {

    /**
     * Identifies the provider type.
     */
    PaymentProviderType getProviderType();

    /**
     * Gets capabilities supported by this provider adapter.
     */
    ProviderCapabilities getCapabilities();

    /**
     * Initiates a payment session or order with the provider.
     */
    NormalizedPaymentResult initiatePayment(NormalizedPaymentRequest request);

    /**
     * Explicitly captures an authorized transaction (used for authorize-then-capture flows).
     */
    NormalizedCaptureResult capturePayment(NormalizedCaptureRequest request);

    /**
     * Issues a refund against a captured payment.
     */
    NormalizedRefundResult refundPayment(NormalizedRefundRequest request);

    /**
     * Queries the canonical status of a payment transaction from the provider.
     */
    NormalizedTransactionStatus getTransactionStatus(String providerTransactionId);

    /**
     * Queries the canonical status of a refund from the provider.
     */
    NormalizedRefundStatus getRefundStatus(String providerRefundId);

    /**
     * Verifies the cryptographic signature of an incoming webhook.
     */
    boolean verifyWebhookSignature(byte[] payload, Map<String, String> headers);

    /**
     * Parses the incoming raw webhook payload into a normalized domain event.
     */
    NormalizedWebhookEvent parseWebhookEvent(byte[] payload, Map<String, String> headers);
}
