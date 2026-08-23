package com.railconnect.user_service.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public class DisableMfaRequest {

    @NotBlank(message = "Password or TOTP code is required to disable MFA")
    @JsonAlias({"password", "code", "totpCode", "token", "otp"})
    private String verification;

    public DisableMfaRequest() {}

    public DisableMfaRequest(String verification) {
        this.verification = verification;
    }

    public String getVerification() {
        return verification;
    }

    public void setVerification(String verification) {
        this.verification = verification != null ? verification.trim() : null;
    }
}
