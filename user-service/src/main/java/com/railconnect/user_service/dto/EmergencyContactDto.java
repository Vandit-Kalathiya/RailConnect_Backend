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
public class EmergencyContactDto {
    private String id;
    private String userId;
    private String name;
    private String relationship;
    private String phoneNumber;
    private String email;
    private Instant createdAt;
}
