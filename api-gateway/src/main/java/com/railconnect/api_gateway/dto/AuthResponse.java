package com.railconnect.api_gateway.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponse {
    private String token;
    @Builder.Default
    private String tokenType = "Bearer";
    private String userId;
    private String email;
    private List<String> roles;
    private long expiresInMs;

    public AuthResponse(String token, String userId, String email, List<String> roles, long expiresInMs) {
        this.token = token;
        this.tokenType = "Bearer";
        this.userId = userId;
        this.email = email;
        this.roles = roles;
        this.expiresInMs = expiresInMs;
    }
}
