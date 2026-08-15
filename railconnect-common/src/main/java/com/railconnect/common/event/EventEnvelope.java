package com.railconnect.common.event;

import java.time.Instant;
import java.util.UUID;

public class EventEnvelope<T> {
    private String eventId;
    private String eventType;
    private String eventVersion;
    private Instant occurredAt;
    private String correlationId;
    private String source;
    private T payload;

    public EventEnvelope() {
        this.eventId = UUID.randomUUID().toString();
        this.eventVersion = "1.0";
        this.occurredAt = Instant.now();
    }

    public EventEnvelope(String eventId, String eventType, String eventVersion, Instant occurredAt, String correlationId, String source, T payload) {
        this.eventId = eventId != null ? eventId : UUID.randomUUID().toString();
        this.eventType = eventType;
        this.eventVersion = eventVersion != null ? eventVersion : "1.0";
        this.occurredAt = occurredAt != null ? occurredAt : Instant.now();
        this.correlationId = correlationId;
        this.source = source;
        this.payload = payload;
    }

    public static <T> EventEnvelope<T> of(String eventType, String source, String correlationId, T payload) {
        return new EventEnvelope<>(
                UUID.randomUUID().toString(),
                eventType,
                "1.0",
                Instant.now(),
                correlationId,
                source,
                payload
        );
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getEventVersion() {
        return eventVersion;
    }

    public void setEventVersion(String eventVersion) {
        this.eventVersion = eventVersion;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public T getPayload() {
        return payload;
    }

    public void setPayload(T payload) {
        this.payload = payload;
    }
}
