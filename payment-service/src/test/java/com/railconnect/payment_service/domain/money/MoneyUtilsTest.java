package com.railconnect.payment_service.domain.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyUtilsTest {

    @ParameterizedTest
    @CsvSource({
            "100.50, INR, 10050",
            "1.00, INR, 100",
            "0.01, INR, 1",
            "99999.99, INR, 9999999",
            "50.25, USD, 5025"
    })
    @DisplayName("Converts BigDecimal to minor units precisely without floating-point error")
    void toMinorUnits(String amountStr, String currency, long expectedMinor) {
        BigDecimal amount = new BigDecimal(amountStr);
        long minor = MoneyUtils.toMinorUnits(amount, currency);
        assertThat(minor).isEqualTo(expectedMinor);
    }

    @ParameterizedTest
    @CsvSource({
            "10050, INR, 100.50",
            "100, INR, 1.00",
            "1, INR, 0.01",
            "9999999, INR, 99999.99"
    })
    @DisplayName("Converts minor units back to BigDecimal accurately")
    void fromMinorUnits(long minorUnits, String currency, String expectedStr) {
        BigDecimal amount = MoneyUtils.fromMinorUnits(minorUnits, currency);
        assertThat(amount).isEqualByComparingTo(new BigDecimal(expectedStr));
    }

    @Test
    @DisplayName("Rejects negative or zero amount")
    void rejectsInvalidAmounts() {
        assertThatThrownBy(() -> MoneyUtils.validate(BigDecimal.ZERO, "INR"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MoneyUtils.validate(new BigDecimal("-10.00"), "INR"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Rejects unsupported currencies")
    void rejectsUnsupportedCurrencies() {
        assertThatThrownBy(() -> MoneyUtils.validate(new BigDecimal("100.00"), "XYZ"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Validates refund amount against captured and previously refunded amounts")
    void validateRefundAmount() {
        BigDecimal captured = new BigDecimal("1000.00");
        BigDecimal previouslyRefunded = new BigDecimal("400.00");

        // Partial refund of 600.00 should pass (400 + 600 = 1000)
        MoneyUtils.validateRefundAmount(new BigDecimal("600.00"), captured, previouslyRefunded, "INR");

        // Refund of 600.01 exceeds remaining (1000 - 400 = 600)
        assertThatThrownBy(() -> MoneyUtils.validateRefundAmount(new BigDecimal("600.01"), captured, previouslyRefunded, "INR"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds remaining refundable balance");
    }
}
