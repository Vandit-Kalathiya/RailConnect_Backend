package com.railconnect.user_service.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionDto {

    private String sessionId;
    private String deviceInfo;
    private String ipAddress;
    private Instant issuedAt;
    private Instant expiresAt;
    private boolean currentSession;
}
