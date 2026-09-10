package com.railconnect.train_catalog_service.allocation.domain;

public record BookingContext(
    String source,
    String priority,
    String idempotencyKey,
    String userId
) {
    public static BookingContext simple(String idempotencyKey, String userId) {
        return new BookingContext("WEB", "NORMAL", idempotencyKey, userId);
    }
}
