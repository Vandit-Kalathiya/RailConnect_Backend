package com.railconnect.payment_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_webhooks")
public class PaymentWebhook {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "event_id", length = 100, nullable = false, unique = true)
    private String eventId;

    @Column(name = "gateway", length = 30, nullable = false)
    private String gateway;

    @Column(name = "payload", columnDefinition = "TEXT", nullable = false)
    private String payload;

    @Column(name = "processed")
    private boolean processed = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public PaymentWebhook() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public PaymentWebhook(String id, String eventId, String gateway, String payload, boolean processed) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.eventId = eventId;
        this.gateway = gateway;
        this.payload = payload;
        this.processed = processed;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getGateway() {
        return gateway;
    }

    public void setGateway(String gateway) {
        this.gateway = gateway;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

    public boolean isProcessed() {
        return processed;
    }

    public void setProcessed(boolean processed) {
        this.processed = processed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
