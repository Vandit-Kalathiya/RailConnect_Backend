package com.railconnect.common.exception;

public class DuplicateResourceException extends BaseException {
    public DuplicateResourceException(String message) {
        super("DUPLICATE_RESOURCE", message);
    }

    public DuplicateResourceException(String resourceName, String fieldName, Object fieldValue) {
        super("DUPLICATE_RESOURCE", String.format("%s already exists with %s: '%s'", resourceName, fieldName, fieldValue));
    }
}
