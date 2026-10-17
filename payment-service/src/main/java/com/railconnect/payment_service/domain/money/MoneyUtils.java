package com.railconnect.payment_service.domain.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Map;
import java.util.Set;

/**
 * Financial-precision money utilities.
 *
 * Rules:
 * - Never use binary floating-point (double/float) for currency.
 * - Provider amounts are in minor units (paise for INR, cents for USD).
 * - Amounts are always validated before any provider call.
 * - Rounding that changes customer value is explicitly rejected.
 */
public final class MoneyUtils {

    private MoneyUtils() {}

    /** Maximum supported amount to catch overflow early */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999.99");

    /** Currencies we support and their minor unit divisors */
    private static final Map<String, Integer> SUPPORTED_CURRENCIES = Map.of(
        "INR", 100,   // paise
        "USD", 100,   // cents
        "EUR", 100    // cents
    );

    /**
     * Convert a BigDecimal rupee/dollar amount to provider minor units (integer).
     * e.g. 100.50 INR -> 10050 paise
     *
     * @throws IllegalArgumentException if rounding would change customer value
     */
    public static long toMinorUnits(BigDecimal amount, String currency) {
        validate(amount, currency);
        int divisor = SUPPORTED_CURRENCIES.get(currency.toUpperCase());

        BigDecimal scaled = amount.multiply(BigDecimal.valueOf(divisor));
        // Reject if any fractional paise would be silently lost
        if (scaled.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
            throw new IllegalArgumentException(
                String.format("Amount %s %s cannot be converted to minor units without rounding", amount, currency));
        }
        return scaled.longValueExact();
    }

    /**
     * Convert provider minor units back to BigDecimal.
     * e.g. 10050 paise INR -> 100.50
     */
    public static BigDecimal fromMinorUnits(long minorUnits, String currency) {
        int divisor = SUPPORTED_CURRENCIES.getOrDefault(currency.toUpperCase(), 100);
        return BigDecimal.valueOf(minorUnits)
                .divide(BigDecimal.valueOf(divisor), 2, RoundingMode.UNNECESSARY);
    }

    /**
     * Full validation of an amount before any provider call.
     *
     * @throws IllegalArgumentException on any financial constraint violation
     */
    public static void validate(BigDecimal amount, String currency) {
        if (amount == null) {
            throw new IllegalArgumentException("Amount must not be null");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive, got: " + amount);
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("Amount exceeds maximum supported value: " + amount);
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Currency must not be blank");
        }
        String upperCurrency = currency.toUpperCase();
        if (!SUPPORTED_CURRENCIES.containsKey(upperCurrency)) {
            throw new IllegalArgumentException("Unsupported currency: " + currency +
                ". Supported: " + SUPPORTED_CURRENCIES.keySet());
        }
        // Reject more decimal places than the currency supports
        int scale = amount.stripTrailingZeros().scale();
        int maxScale = 2; // All supported currencies use 2 decimal places
        if (scale > maxScale) {
            throw new IllegalArgumentException(
                String.format("Amount %s has too many decimal places for currency %s (max %d)",
                    amount, currency, maxScale));
        }
    }

    /**
     * Validate a refund amount against remaining refundable balance.
     *
     * @param requestedAmount  the amount requested for refund
     * @param capturedAmount   what was actually captured from the provider
     * @param refundedAmount   what has already been refunded (confirmed completions only)
     */
    public static void validateAmount(BigDecimal amount, String currency) {
        validate(amount, currency);
    }

    public static void validateRefundAmount(BigDecimal requestedAmount,
                                            BigDecimal capturedAmount,
                                            BigDecimal refundedAmount) {
        validateRefundAmount(requestedAmount, capturedAmount, refundedAmount, "INR");
    }

    public static void validateRefundAmount(BigDecimal requestedAmount,
                                            BigDecimal capturedAmount,
                                            BigDecimal refundedAmount,
                                            String currency) {
        validate(requestedAmount, currency);
        BigDecimal remaining = capturedAmount.subtract(refundedAmount);
        if (requestedAmount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException(
                String.format(
                    "Refund amount %s %s exceeds remaining refundable balance %s (captured=%s, refunded=%s)",
                    requestedAmount, currency, remaining, capturedAmount, refundedAmount));
        }
    }

    /**
     * Returns the supported currency codes.
     */
    public static Set<String> supportedCurrencies() {
        return SUPPORTED_CURRENCIES.keySet();
    }
}
