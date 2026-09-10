package com.railconnect.train_catalog_service.allocation.domain;

public enum AllocationStatus {
    PREVIEW,
    HELD,
    CONFIRMED,
    RELEASED,
    EXPIRED,
    CANCELLED,
    FAILED,
    REALLOCATED
}
