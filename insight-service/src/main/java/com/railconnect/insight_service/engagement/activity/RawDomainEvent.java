package com.railconnect.insight_service.engagement.activity;

import java.util.Map;

/**
 * What actually arrives off Kafka, before normalization: either a {@code railconnect-common}
 * {@code EventEnvelope}-wrapped message ({@code booking.events}, {@code payment.events},
 * {@code inventory.events}, {@code review.events}) or a raw, non-enveloped domain record
 * (the simulation platform's delay/train-state topics) - see {@link ActivityNormalizer}.
 */
public record RawDomainEvent(String topic, String key, Map<String, Object> value) {

    public boolean isEnvelope() {
        return value.containsKey("eventType") && value.containsKey("payload");
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> envelopePayload() {
        Object payload = value.get("payload");
        return payload instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    public String envelopeEventType() {
        Object eventType = value.get("eventType");
        return eventType != null ? String.valueOf(eventType) : null;
    }
}
