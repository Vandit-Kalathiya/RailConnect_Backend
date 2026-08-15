package com.railconnect.notification_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.RegisterDeviceTokenRequest;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.entity.DeviceToken;
import com.railconnect.notification_service.entity.Notification;
import com.railconnect.notification_service.event.NotificationEventPublisher;
import com.railconnect.notification_service.repository.DeviceTokenRepository;
import com.railconnect.notification_service.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationTemplateEngine templateEngine;
    private final NotificationEventPublisher eventPublisher;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   DeviceTokenRepository deviceTokenRepository,
                                   NotificationTemplateEngine templateEngine,
                                   NotificationEventPublisher eventPublisher) {
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.templateEngine = templateEngine;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public NotificationDto sendNotification(SendNotificationRequest request) {
        String renderedContent = templateEngine.render(request.getTemplateName(), request.getTemplateParams());
        String subject = request.getSubject() != null ? request.getSubject() : "RailConnect Alert - " + request.getTemplateName();

        Notification notification = new Notification(
                UUID.randomUUID().toString(),
                request.getUserId(),
                request.getTemplateName(),
                request.getChannel(),
                request.getRecipient(),
                subject,
                renderedContent,
                "SENT"
        );

        Notification saved = notificationRepository.save(notification);
        NotificationDto dto = mapToDto(saved);

        eventPublisher.publishNotificationSent(saved.getId(), dto);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationDto> getUserInbox(String userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::mapToDto);
    }

    @Override
    @Transactional
    public void markAsRead(String notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));

        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Override
    @Transactional
    public void registerDeviceToken(String userId, RegisterDeviceTokenRequest request) {
        deviceTokenRepository.findByToken(request.getToken()).ifPresentOrElse(
                dt -> {
                    dt.setUserId(userId);
                    dt.setPlatform(request.getPlatform());
                    dt.setUpdatedAt(Instant.now());
                    deviceTokenRepository.save(dt);
                },
                () -> {
                    DeviceToken dt = new DeviceToken(
                            UUID.randomUUID().toString(),
                            userId,
                            request.getToken(),
                            request.getPlatform()
                    );
                    deviceTokenRepository.save(dt);
                }
        );
    }

    private NotificationDto mapToDto(Notification notification) {
        return new NotificationDto(
                notification.getId(),
                notification.getUserId(),
                notification.getTemplateName(),
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getContent(),
                notification.getStatus(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
