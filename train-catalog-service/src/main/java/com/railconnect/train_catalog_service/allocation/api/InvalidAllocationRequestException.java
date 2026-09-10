package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.common.exception.BaseException;

public class InvalidAllocationRequestException extends BaseException {

    public InvalidAllocationRequestException(String errorCode) {
        super(errorCode, errorCode);
    }

    public InvalidAllocationRequestException(String errorCode, String message) {
        super(errorCode, message);
    }

    public String getErrorCode() {
        return getCode();
    }
}
