package com.railconnect.user_service.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MfaSetupResponse {

    private String secret;
    private String otpauthUrl;
    private String qrCode;

    @JsonProperty("secretKey")
    public String getSecretKey() {
        return secret;
    }

    @JsonProperty("manualEntryKey")
    public String getManualEntryKey() {
        return secret;
    }

    @JsonProperty("otpAuthUrl")
    public String getOtpAuthUrl() {
        return otpauthUrl;
    }

    @JsonProperty("qrCodeUrl")
    public String getQrCodeUrl() {
        return qrCode;
    }

    @JsonProperty("qrCodeDataUrl")
    public String getQrCodeDataUrl() {
        return qrCode;
    }
}
