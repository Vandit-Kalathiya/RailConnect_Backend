package com.railconnect.user_service.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public class MfaVerifyRequest {

    @NotBlank(message = "MFA session token is required")
    @JsonAlias({"sessionToken", "token", "mfaToken"})
    private String mfaSessionToken;

    @NotBlank(message = "Verification code is required")
    @JsonAlias({"totpCode", "token", "otp", "totp", "totp_code", "backupCode", "verificationCode"})
    private String code; // Can be a 6-digit TOTP code or an 8-character backup code

    public MfaVerifyRequest() {}

    public MfaVerifyRequest(String mfaSessionToken, String code) {
        this.mfaSessionToken = mfaSessionToken;
        setCode(code);
    }

    public String getMfaSessionToken() {
        return mfaSessionToken;
    }

    public void setMfaSessionToken(String mfaSessionToken) {
        this.mfaSessionToken = mfaSessionToken != null ? mfaSessionToken.trim() : null;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code != null ? code.replaceAll("\\s+", "").replace("-", "").trim() : null;
    }
}
