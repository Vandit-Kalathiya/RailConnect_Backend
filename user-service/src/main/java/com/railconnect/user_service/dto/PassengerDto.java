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
public class PassengerDto {
    private String id;
    private String userId;
    private String fullName;
    private int age;
    private String gender;
    private String berthPreference;
    private String foodPreference;
    private boolean seniorCitizen;
    private Instant createdAt;
    private Instant updatedAt;
}
