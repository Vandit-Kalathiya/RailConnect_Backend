package com.railconnect.payment_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InitiatePaymentRequest {

    @NotBlank(message = "Booking ID is required")
    private String bookingId;

    @NotBlank(message = "PNR is required")
    private String pnr;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be positive")
    private BigDecimal amount;

    @Builder.Default
    private String currency = "INR";

    @NotBlank(message = "Payment gateway is required (RAZORPAY, CASHFREE)")
    private String paymentGateway;

    /**
     * Preferred instrument, e.g. {@code UPI}, {@code CARD}, {@code NET_BANKING}, {@code WALLET}.
     * Optional: the provider's own checkout always lets the customer change it.
     */
    private String paymentMethod;

    private String idempotencyKey;

    // ─── Optional customer details, forwarded to the provider for prefill/receipts ───

    @Size(max = 120, message = "Customer name must be at most 120 characters")
    private String customerName;

    @Email(message = "Customer email must be a valid address")
    @Size(max = 160, message = "Customer email must be at most 160 characters")
    private String customerEmail;

    @Pattern(regexp = "^$|^[0-9+\\-\\s]{7,20}$", message = "Customer phone must be a valid phone number")
    private String customerPhone;

    /** Optional server-to-server webhook URL override, forwarded to the provider. */
    @Size(max = 512, message = "Notify URL must be at most 512 characters")
    private String notifyUrl;

    /**
     * Convenience constructor matching the original six-argument shape, so existing callers and
     * tests keep compiling while the customer/notify fields stay optional.
     */
    public InitiatePaymentRequest(String bookingId, String pnr, BigDecimal amount, String currency,
                                  String paymentGateway, String idempotencyKey) {
        this(bookingId, pnr, amount, currency, paymentGateway, null, idempotencyKey,
                null, null, null, null);
    }
}
