package com.railconnect.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RealtimePushMessage implements Serializable {

    @Builder.Default
    private String id = UUID.randomUUID().toString();
    private String eventType;      // NOTIFICATION, INSIGHT, BOOKING_UPDATE, PAYMENT_UPDATE, TRAIN_UPDATE, SYSTEM_ALERT
    private String recipientId;    // Specific userId or "BROADCAST"
    private String title;
    private String message;
    @Builder.Default
    private String severity = "INFO";       // INFO, SUCCESS, WARNING, DANGER
    private Map<String, Object> payload;
    @Builder.Default
    private Instant timestamp = Instant.now();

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
}
