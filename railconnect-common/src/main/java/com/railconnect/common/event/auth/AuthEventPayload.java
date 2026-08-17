package com.railconnect.common.event.auth;

import java.time.Instant;
import java.util.Map;

public class AuthEventPayload {

    private AuthEventType eventType;
    private String userId;
    private String email;
    private String phoneNumber;
    private String ipAddress;
    private String userAgent;
    private Instant timestamp;
    private Map<String, Object> metadata;

    public AuthEventPayload() {
        this.timestamp = Instant.now();
    }

    public AuthEventPayload(AuthEventType eventType, String userId, String email, String phoneNumber,
                            String ipAddress, String userAgent, Instant timestamp, Map<String, Object> metadata) {
        this.eventType = eventType;
        this.userId = userId;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.timestamp = timestamp != null ? timestamp : Instant.now();
        this.metadata = metadata;
    }

    public static Builder builder() {
        return new Builder();
    }

    public AuthEventType getEventType() {
        return eventType;
    }

    public void setEventType(AuthEventType eventType) {
        this.eventType = eventType;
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

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }

    public static class Builder {
        private AuthEventType eventType;
        private String userId;
        private String email;
        private String phoneNumber;
        private String ipAddress;
        private String userAgent;
        private Instant timestamp = Instant.now();
        private Map<String, Object> metadata;

        public Builder eventType(AuthEventType eventType) {
            this.eventType = eventType;
            return this;
        }

        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder phoneNumber(String phoneNumber) {
            this.phoneNumber = phoneNumber;
            return this;
        }

        public Builder ipAddress(String ipAddress) {
            this.ipAddress = ipAddress;
            return this;
        }

        public Builder userAgent(String userAgent) {
            this.userAgent = userAgent;
            return this;
        }

        public Builder timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder metadata(Map<String, Object> metadata) {
            this.metadata = metadata;
            return this;
        }

        public AuthEventPayload build() {
            return new AuthEventPayload(eventType, userId, email, phoneNumber, ipAddress, userAgent, timestamp, metadata);
        }
    }
}
