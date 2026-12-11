package com.railconnect.common.event.user;

import java.time.Instant;

/**
 * Cross-service event published to {@code user.events} after a user account
 * is deleted from {@code user-service}. Downstream services consume this event
 * to delete or anonymize user-owned records in their own databases.
 */
public class UserDeletedEvent {

    private String userId;
    private String email;
    private Instant deletedAt;

    public UserDeletedEvent() {
    }

    public UserDeletedEvent(String userId, String email, Instant deletedAt) {
        this.userId = userId;
        this.email = email;
        this.deletedAt = deletedAt;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}
