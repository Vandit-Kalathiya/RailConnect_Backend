package com.railconnect.insight_service.engagement.activity;

import java.time.Instant;
import java.util.Map;

/**
 * Canonical internal representation of a real platform activity, per the documented envelope
 * (04 - Activity Event Taxonomy &amp; Schema). Every external event shape (whatever
 * {@code booking-service}/{@code train-catalog-service}/{@code payment-service}/{@code review-service}/
 * {@code simulation-service} actually publish) is mapped into exactly this shape by
 * {@link ActivityNormalizer} before anything downstream (aggregation, triggers, ranking) ever
 * sees it - so the engagement module's internals never need to know a source service's schema.
 */
public record ActivityEvent(
        String eventId,
        String eventType,
        String eventVersion,
        Instant occurredAt,
        String correlationId,
        String userId,
        String sessionId,
        String entityType,
        String entityId,
        String source,
        Map<String, Object> payload) {

    public ActivityEvent {
        payload = payload != null ? Map.copyOf(payload) : Map.of();
    }

    public Integer payloadInt(String key) {
        Object value = payload.get(key);
        return value instanceof Number number ? number.intValue() : null;
    }

    public String payloadString(String key) {
        Object value = payload.get(key);
        return value != null ? String.valueOf(value) : null;
    }

    /** Compact string used as the aggregator's rolling-window entry (05) - not the full event, just enough to be useful. */
    public String summarize() {
        return eventType + ":" + (entityId != null ? entityId : "") + ":" + occurredAt;
    }
}
