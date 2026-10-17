package com.railconnect.user_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDto {
    private String id;
    private String email;
    private String fullName;
    private String phoneNumber;
    private String profilePictureUrl;
    private LocalDate dateOfBirth;
    private String gender;
    private int totalBookings;
    private Instant createdAt;
    private Instant updatedAt;

    @Builder.Default
    private List<String> roles = new ArrayList<>();

    public UserDto(String id, String email, String fullName, String phoneNumber, String profilePictureUrl,
                   LocalDate dateOfBirth, String gender, int totalBookings, Instant createdAt, Instant updatedAt) {
        this(id, email, fullName, phoneNumber, profilePictureUrl, dateOfBirth, gender, totalBookings, createdAt, updatedAt, new ArrayList<>());
    }

    public UserDto(String id, String email, String fullName, String phoneNumber, String profilePictureUrl,
                   LocalDate dateOfBirth, String gender, int totalBookings, Instant createdAt, Instant updatedAt,
                   List<String> roles) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.phoneNumber = phoneNumber;
        this.profilePictureUrl = profilePictureUrl;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.totalBookings = totalBookings;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.roles = roles != null ? roles : new ArrayList<>();
    }
}
