package com.railconnect.notification_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {
    private String id;
    private String userId;
    private String templateName;
    private String channel;
    private String recipient;
    private String subject;
    private String content;
    private String status;
    private boolean isRead;
    private Instant createdAt;
}
