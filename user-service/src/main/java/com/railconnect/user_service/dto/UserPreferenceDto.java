package com.railconnect.user_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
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
}
