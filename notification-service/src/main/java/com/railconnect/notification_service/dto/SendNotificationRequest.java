package com.railconnect.notification_service.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public class SendNotificationRequest {

    @NotBlank(message = "User ID is required")
    private String userId;

    @NotBlank(message = "Template name is required")
    private String templateName;

    @NotBlank(message = "Channel is required (EMAIL, SMS, PUSH, IN_APP)")
    private String channel;

    @NotBlank(message = "Recipient is required")
    private String recipient;

    private String subject;
    private Map<String, Object> templateParams;

    public SendNotificationRequest() {}

    public SendNotificationRequest(String userId, String templateName, String channel, String recipient, String subject, Map<String, Object> templateParams) {
        this.userId = userId;
        this.templateName = templateName;
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.templateParams = templateParams;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getTemplateName() {
        return templateName;
    }

    public void setTemplateName(String templateName) {
        this.templateName = templateName;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getRecipient() {
        return recipient;
    }

    public void setRecipient(String recipient) {
        this.recipient = recipient;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public Map<String, Object> getTemplateParams() {
        return templateParams;
    }

    public void setTemplateParams(Map<String, Object> templateParams) {
        this.templateParams = templateParams;
    }
}
