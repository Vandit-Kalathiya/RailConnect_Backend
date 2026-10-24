package com.railconnect.payment_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response returned when a payment session is created.
 *
 * <p>Carries everything the browser needs to open the provider's own checkout, and nothing that
 * would let it fabricate a successful payment: the provider's public key id (Razorpay) or payment
 * session id (Cashfree), plus the internal transaction id used for server-side verification.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InitiatePaymentResponse {

    /** RailConnect internal payment/transaction id — the handle used for verification. */
    private String paymentId;

    private String bookingId;
    private String pnr;
    private BigDecimal amount;
    private String currency;

    /** {@code RAZORPAY} or {@code CASHFREE}. */
    private String paymentGateway;

    /**
     * Provider order reference.
     * Razorpay: {@code order_xxx}. Cashfree: the Cashfree {@code order_id}.
     */
    private String gatewayOrderId;

    private String status;

    /**
     * Razorpay public key id, safe to expose to the browser. Null for Cashfree.
     */
    private String keyId;

    /**
     * Cashfree {@code payment_session_id}, passed to the Cashfree JS SDK. Null for Razorpay.
     */
    private String paymentSessionId;

    /**
     * Cashfree JS SDK mode ({@code sandbox} | {@code production}). Null for Razorpay.
     */
    private String checkoutMode;

    /**
     * True when the backend captures the payment explicitly after verification
     * (Razorpay {@code MANUAL} capture mode).
     */
    private boolean manualCapture;

    /**
     * Seconds remaining in the payment window, counted from this response.
     *
     * <p>The window is the product-mandated 5 minutes. It is issued by the backend rather than
     * hard-coded in the browser so that the countdown the customer sees and the sweeper that
     * expires the transaction can never drift apart.
     */
    private long paymentWindowSeconds;

    /** Absolute instant the payment window closes, in ISO-8601 UTC. */
    private Instant expiresAt;

    public InitiatePaymentResponse(String paymentId, String bookingId, String pnr, BigDecimal amount,
                                   String currency, String paymentGateway, String gatewayOrderId,
                                   String status) {
        this(paymentId, bookingId, pnr, amount, currency, paymentGateway, gatewayOrderId, status,
                null, null, null, false, 0L, null);
    }
}
