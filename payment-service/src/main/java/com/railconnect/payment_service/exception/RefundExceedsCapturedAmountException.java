package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;
import java.math.BigDecimal;

public class RefundExceedsCapturedAmountException extends BaseException {
    public RefundExceedsCapturedAmountException(BigDecimal requested, BigDecimal remaining, String currency) {
        super("REFUND_EXCEEDS_CAPTURED_AMOUNT",
            String.format("Refund amount %s %s exceeds remaining refundable balance %s %s",
                requested, currency, remaining, currency));
    }
}
