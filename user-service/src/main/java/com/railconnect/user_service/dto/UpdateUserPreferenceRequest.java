package com.railconnect.user_service.dto;

public class UpdateUserPreferenceRequest {
    private String preferredClass;
    private String preferredBerth;
    private String preferredLanguage;
    private Boolean emailNotifications;
    private Boolean smsNotifications;
    private Boolean pushNotifications;

    public UpdateUserPreferenceRequest() {}

    public UpdateUserPreferenceRequest(String preferredClass, String preferredBerth, String preferredLanguage, Boolean emailNotifications, Boolean smsNotifications, Boolean pushNotifications) {
        this.preferredClass = preferredClass;
        this.preferredBerth = preferredBerth;
        this.preferredLanguage = preferredLanguage;
        this.emailNotifications = emailNotifications;
        this.smsNotifications = smsNotifications;
        this.pushNotifications = pushNotifications;
    }

    public String getPreferredClass() {
        return preferredClass;
    }

    public void setPreferredClass(String preferredClass) {
        this.preferredClass = preferredClass;
    }

    public String getPreferredBerth() {
        return preferredBerth;
    }

    public void setPreferredBerth(String preferredBerth) {
        this.preferredBerth = preferredBerth;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public Boolean getEmailNotifications() {
        return emailNotifications;
    }

    public void setEmailNotifications(Boolean emailNotifications) {
        this.emailNotifications = emailNotifications;
    }

    public Boolean getSmsNotifications() {
        return smsNotifications;
    }

    public void setSmsNotifications(Boolean smsNotifications) {
        this.smsNotifications = smsNotifications;
    }

    public Boolean getPushNotifications() {
        return pushNotifications;
    }

    public void setPushNotifications(Boolean pushNotifications) {
        this.pushNotifications = pushNotifications;
    }
}
