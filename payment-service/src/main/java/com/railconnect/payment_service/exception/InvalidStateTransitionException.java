package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

public class InvalidStateTransitionException extends BaseException {
    public InvalidStateTransitionException(String code, String message) {
        super(code, message);
    }
}
