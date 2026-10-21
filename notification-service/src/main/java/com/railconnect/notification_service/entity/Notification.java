package com.railconnect.notification_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@Getter
@Setter
public class Notification {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "template_name", length = 100, nullable = false)
    private String templateName;

    @Column(name = "channel", length = 30, nullable = false)
    private String channel; // "EMAIL", "SMS", "PUSH", "IN_APP"

    @Column(name = "recipient", length = 255, nullable = false)
    private String recipient;

    @Column(name = "subject", length = 255)
    private String subject;

    @Column(name = "content", columnDefinition = "TEXT", nullable = false)
    private String content;

    @Column(name = "status", length = 30, nullable = false)
    private String status; // "SENT", "FAILED", "PENDING"

    @Column(name = "is_read")
    private boolean isRead = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Notification() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public Notification(String id, String userId, String templateName, String channel, String recipient, String subject, String content, String status) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.userId = userId;
        this.templateName = templateName;
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.content = content;
        this.status = status;
        this.createdAt = Instant.now();
    }
}
