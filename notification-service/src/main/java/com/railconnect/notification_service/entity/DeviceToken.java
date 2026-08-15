package com.railconnect.notification_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_tokens")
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

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
