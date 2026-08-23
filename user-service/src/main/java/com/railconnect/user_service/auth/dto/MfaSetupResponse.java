package com.railconnect.user_service.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class MfaSetupResponse {

    private String secret;
    private String otpauthUrl;
    private String qrCode;

    public MfaSetupResponse() {}

    public MfaSetupResponse(String secret, String otpauthUrl, String qrCode) {
        this.secret = secret;
        this.otpauthUrl = otpauthUrl;
        this.qrCode = qrCode;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    @JsonProperty("secretKey")
    public String getSecretKey() {
        return secret;
    }

    @JsonProperty("manualEntryKey")
    public String getManualEntryKey() {
        return secret;
    }

    public String getOtpauthUrl() {
        return otpauthUrl;
    }

    public void setOtpauthUrl(String otpauthUrl) {
        this.otpauthUrl = otpauthUrl;
    }

    @JsonProperty("otpAuthUrl")
    public String getOtpAuthUrl() {
        return otpauthUrl;
    }

    public String getQrCode() {
        return qrCode;
    }

    public void setQrCode(String qrCode) {
        this.qrCode = qrCode;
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
