package com.railconnect.insight_service.event.outbox;

/** Lifecycle of an outbox row. */
public enum OutboxStatus {
    /** Written, awaiting first delivery attempt. */
    PENDING,
    /** Leased by a poller instance and being published right now. */
    IN_PROGRESS,
    /** Delivered to Kafka. */
    PUBLISHED,
    /** Exhausted its retries; retained for operator inspection and replay. */
    FAILED
}
