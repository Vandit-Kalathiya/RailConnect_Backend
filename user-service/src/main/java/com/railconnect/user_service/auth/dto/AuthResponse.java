package com.railconnect.user_service.auth.dto;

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

    private String accessToken;
    private String refreshToken;
    @Builder.Default
    private String tokenType = "Bearer";
    private long expiresIn;
    private String userId;
    private String email;
    private List<String> roles;
    @Builder.Default
    private boolean mfaRequired = false;
    private String mfaSessionToken;

    public AuthResponse(String accessToken, String refreshToken, long expiresIn,
                        String userId, String email, List<String> roles) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.tokenType = "Bearer";
        this.expiresIn = expiresIn;
        this.userId = userId;
        this.email = email;
        this.roles = roles;
        this.mfaRequired = false;
    }

    public static AuthResponse mfaRequired(String mfaSessionToken) {
        AuthResponse response = new AuthResponse();
        response.setMfaRequired(true);
        response.setMfaSessionToken(mfaSessionToken);
        return response;
    }
}
