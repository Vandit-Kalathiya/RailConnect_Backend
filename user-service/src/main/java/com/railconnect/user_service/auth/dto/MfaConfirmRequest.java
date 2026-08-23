package com.railconnect.user_service.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;

@JsonIgnoreProperties(ignoreUnknown = true)
public class MfaConfirmRequest {

    @NotBlank(message = "TOTP verification code is required")
    @JsonProperty("totpCode")
    @JsonAlias({"code", "token", "otp", "totp", "totp_code", "verificationCode", "verification"})
    private String totpCode;

    public MfaConfirmRequest() {}

    public MfaConfirmRequest(String totpCode) {
        setTotpCode(totpCode);
    }

    public String getTotpCode() {
        return totpCode;
    }

    @JsonSetter("totpCode")
    public void setTotpCode(String totpCode) {
        if (totpCode != null) {
            this.totpCode = totpCode.replaceAll("\\s+", "").replace("-", "").trim();
        } else {
            this.totpCode = null;
        }
    }

    @JsonSetter("code")
    public void setCode(String code) {
        setTotpCode(code);
    }

    @JsonSetter("token")
    public void setToken(String token) {
        setTotpCode(token);
    }

    @JsonSetter("otp")
    public void setOtp(String otp) {
        setTotpCode(otp);
    }
}
