package com.railconnect.user_service.auth.dto;

import jakarta.validation.constraints.NotBlank;

public class MfaVerifyRequest {

    @NotBlank(message = "MFA session token is required")
    private String mfaSessionToken;

    @NotBlank(message = "Code is required")
    private String code; // Can be a 6-digit TOTP code or an 8-character backup code

    public MfaVerifyRequest() {}

    public MfaVerifyRequest(String mfaSessionToken, String code) {
        this.mfaSessionToken = mfaSessionToken;
        this.code = code;
    }

    public String getMfaSessionToken() {
        return mfaSessionToken;
    }

    public void setMfaSessionToken(String mfaSessionToken) {
        this.mfaSessionToken = mfaSessionToken;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
