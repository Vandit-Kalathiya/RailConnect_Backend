package com.railconnect.user_service.auth.dto;

public class MfaSetupResponse {

    private String secret;
    private String otpauthUrl;

    public MfaSetupResponse() {}

    public MfaSetupResponse(String secret, String otpauthUrl) {
        this.secret = secret;
        this.otpauthUrl = otpauthUrl;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getOtpauthUrl() {
        return otpauthUrl;
    }

    public void setOtpauthUrl(String otpauthUrl) {
        this.otpauthUrl = otpauthUrl;
    }
}
