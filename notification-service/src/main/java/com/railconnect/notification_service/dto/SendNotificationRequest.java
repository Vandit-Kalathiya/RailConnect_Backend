package com.railconnect.notification_service.dto;

import jakarta.validation.constraints.NotBlank;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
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
}
