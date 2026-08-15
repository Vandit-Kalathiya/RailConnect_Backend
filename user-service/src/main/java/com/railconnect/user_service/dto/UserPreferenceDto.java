package com.railconnect.user_service.dto;

import java.time.Instant;

public class UserPreferenceDto {
    private String id;
    private String userId;
    private String preferredClass;
    private String preferredBerth;
    private String preferredLanguage;
    private boolean emailNotifications;
    private boolean smsNotifications;
    private boolean pushNotifications;
    private Instant updatedAt;

    public UserPreferenceDto() {}

    public UserPreferenceDto(String id, String userId, String preferredClass, String preferredBerth, String preferredLanguage, boolean emailNotifications, boolean smsNotifications, boolean pushNotifications, Instant updatedAt) {
        this.id = id;
        this.userId = userId;
        this.preferredClass = preferredClass;
        this.preferredBerth = preferredBerth;
        this.preferredLanguage = preferredLanguage;
        this.emailNotifications = emailNotifications;
        this.smsNotifications = smsNotifications;
        this.pushNotifications = pushNotifications;
        this.updatedAt = updatedAt;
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

    public String getPreferredClass() {
        return preferredClass;
    }

    public void setPreferredClass(String preferredClass) {
        this.preferredClass = preferredClass;
    }

    public String getPreferredBerth() {
        return preferredBerth;
    }

    public void setPreferredBerth(String preferredBerth) {
        this.preferredBerth = preferredBerth;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public boolean isEmailNotifications() {
        return emailNotifications;
    }

    public void setEmailNotifications(boolean emailNotifications) {
        this.emailNotifications = emailNotifications;
    }

    public boolean isSmsNotifications() {
        return smsNotifications;
    }

    public void setSmsNotifications(boolean smsNotifications) {
        this.smsNotifications = smsNotifications;
    }

    public boolean isPushNotifications() {
        return pushNotifications;
    }

    public void setPushNotifications(boolean pushNotifications) {
        this.pushNotifications = pushNotifications;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
