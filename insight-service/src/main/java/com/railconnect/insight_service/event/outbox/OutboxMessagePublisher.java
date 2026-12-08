package com.railconnect.insight_service.event.outbox;

/**
 * Sends one outbox row to its destination.
 * <p>
 * Separated from {@link OutboxPublisherScheduler} so the delivery/retry logic can be tested against
 * a controlled failure without a live broker, and so the transport could be swapped without
 * touching the leasing and backoff behaviour.
 */
@FunctionalInterface
public interface OutboxMessagePublisher {

    /**
     * Publishes one row.
     *
     * @throws Exception when delivery fails. The caller applies backoff and retries; it must not be
     *                   caught here, because swallowing is what made the original implementation
     *                   lose events silently.
     */
    void publish(OutboxEventEntity row) throws Exception;
}
