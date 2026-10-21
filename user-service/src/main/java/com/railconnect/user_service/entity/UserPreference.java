package com.railconnect.user_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
public class UserPreference {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "preferred_class", length = 20)
    private String preferredClass;

    @Column(name = "preferred_berth", length = 30)
    private String preferredBerth;

    @Column(name = "preferred_language", length = 20)
    private String preferredLanguage = "en";

    @Column(name = "email_notifications")
    private boolean emailNotifications = true;

    @Column(name = "sms_notifications")
    private boolean smsNotifications = true;

    @Column(name = "push_notifications")
    private boolean pushNotifications = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public UserPreference() {
        this.id = UUID.randomUUID().toString();
        this.updatedAt = Instant.now();
    }

    public UserPreference(String id, User user) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.user = user;
        this.updatedAt = Instant.now();
    }
}
