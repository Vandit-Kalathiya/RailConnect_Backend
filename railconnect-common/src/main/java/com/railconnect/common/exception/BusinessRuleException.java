package com.railconnect.common.exception;

public class BusinessRuleException extends BaseException {
    public BusinessRuleException(String code, String message) {
        super(code, message);
    }

    public BusinessRuleException(String message) {
        super("BUSINESS_RULE_VIOLATION", message);
    }
}
