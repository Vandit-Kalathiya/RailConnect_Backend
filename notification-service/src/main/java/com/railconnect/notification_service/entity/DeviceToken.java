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
@Table(name = "device_tokens")
@Getter
@Setter
public class DeviceToken {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "token", length = 255, nullable = false, unique = true)
    private String token;

    @Column(name = "platform", length = 20, nullable = false)
    private String platform; // "ANDROID", "IOS", "WEB"

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public DeviceToken() {
        this.id = UUID.randomUUID().toString();
        this.updatedAt = Instant.now();
    }

    public DeviceToken(String id, String userId, String token, String platform) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.userId = userId;
        this.token = token;
        this.platform = platform;
        this.updatedAt = Instant.now();
    }
}
