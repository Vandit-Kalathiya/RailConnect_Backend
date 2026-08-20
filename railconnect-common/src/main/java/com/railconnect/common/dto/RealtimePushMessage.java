package com.railconnect.common.dto;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class RealtimePushMessage implements Serializable {

    private String id;
    private String eventType;      // NOTIFICATION, INSIGHT, BOOKING_UPDATE, PAYMENT_UPDATE, TRAIN_UPDATE, SYSTEM_ALERT
    private String recipientId;    // Specific userId or "BROADCAST"
    private String title;
    private String message;
    private String severity;       // INFO, SUCCESS, WARNING, DANGER
    private Map<String, Object> payload;
    private Instant timestamp;

    public RealtimePushMessage() {
        this.id = UUID.randomUUID().toString();
        this.timestamp = Instant.now();
        this.severity = "INFO";
    }

    public RealtimePushMessage(String eventType, String recipientId, String title, String message, String severity, Map<String, Object> payload) {
        this.id = UUID.randomUUID().toString();
        this.eventType = eventType;
        this.recipientId = recipientId;
        this.title = title;
        this.message = message;
        this.severity = severity != null ? severity : "INFO";
        this.payload = payload;
        this.timestamp = Instant.now();
    }

    public static RealtimePushMessage of(String eventType, String recipientId, String title, String message, String severity, Map<String, Object> payload) {
        return new RealtimePushMessage(eventType, recipientId, title, message, severity, payload);
    }

    public static RealtimePushMessage broadcast(String eventType, String title, String message, String severity, Map<String, Object> payload) {
        return new RealtimePushMessage(eventType, "BROADCAST", title, message, severity, payload);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getRecipientId() {
        return recipientId;
    }

    public void setRecipientId(String recipientId) {
        this.recipientId = recipientId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public void setPayload(Map<String, Object> payload) {
        this.payload = payload;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }
}
