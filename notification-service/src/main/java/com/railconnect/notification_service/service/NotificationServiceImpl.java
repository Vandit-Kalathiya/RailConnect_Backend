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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(NotificationServiceImpl.class);

    /** Upper bound on catch-up results, so a reconnect cannot pull unbounded history. */
    private static final int MAX_SYNC_LIMIT = 200;

    /** Window within which identical (userId, subject) notifications are treated as duplicates. */
    private static final Duration DEDUPE_WINDOW = Duration.ofSeconds(10);

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationTemplateEngine templateEngine;
    private final NotificationEventPublisher eventPublisher;
    private final EmailService emailService;
    private final RealtimePushService realtimePushService;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   DeviceTokenRepository deviceTokenRepository,
                                   NotificationTemplateEngine templateEngine,
                                   NotificationEventPublisher eventPublisher,
                                   EmailService emailService,
                                   RealtimePushService realtimePushService) {
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.templateEngine = templateEngine;
        this.eventPublisher = eventPublisher;
        this.emailService = emailService;
        this.realtimePushService = realtimePushService;
    }

    @Override
    @Transactional
    public NotificationDto sendNotification(SendNotificationRequest request) {
        log.info(">> [NOTIFICATION] Rendering template '{}' for recipient '{}' via channel '{}'",
                request.getTemplateName(), request.getRecipient(), request.getChannel());

        String renderedContent = templateEngine.render(request.getTemplateName(), request.getTemplateParams());
        String subject = request.getSubject() != null ? request.getSubject() : "RailConnect Alert - " + request.getTemplateName();

        // Deduplication: suppress duplicate notifications for the same user and subject within the dedupe window
        if (request.getUserId() != null && !request.getUserId().isBlank()) {
            Instant dedupeCutoff = Instant.now().minus(DEDUPE_WINDOW);
            java.util.Optional<Notification> existingOpt = notificationRepository.findFirstByUserIdAndSubjectOrderByCreatedAtDesc(request.getUserId(), subject);
            if (existingOpt.isPresent()
                    && existingOpt.get().getCreatedAt() != null
                    && existingOpt.get().getCreatedAt().isAfter(dedupeCutoff)) {
                log.info(">> [NOTIFICATION DEDUPE] Suppressing duplicate notification for user='{}', subject='{}' (existing id='{}')",
                        request.getUserId(), subject, existingOpt.get().getId());
                return mapToDto(existingOpt.get());
            }
        }

        // Dispatch via physical channel if EMAIL
        if ("EMAIL".equalsIgnoreCase(request.getChannel()) && request.getRecipient() != null) {
            try {
                emailService.sendHtmlEmail(request.getRecipient(), subject, renderedContent);
            } catch (Exception e) {
                log.warn(">> [NOTIFICATION WARN] Email dispatch completed with warning: {}", e.getMessage());
            }
        }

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
        log.info(">> [NOTIFICATION] Saved notification entity id='{}' for user='{}'", saved.getId(), saved.getUserId());
        NotificationDto dto = mapToDto(saved);

        // Push real-time event to connected UI client via WebSocket
        try {
            realtimePushService.sendPrivateNotification(saved.getUserId(), dto);
        } catch (Exception e) {
            log.warn(">> [NOTIFICATION WARN] Failed to push notification over WebSocket for user='{}': {}",
                    saved.getUserId(), e.getMessage());
        }

        eventPublisher.publishNotificationSent(saved.getId(), dto);
        log.info(">> [NOTIFICATION] Dispatched notification.sent event for id='{}'", saved.getId());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationDto> getUserInbox(String userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::mapToDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationDto> getNotificationsSince(String userId, Instant since, int limit) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        // Clamp the limit: an unbounded catch-up query lets a reconnecting client pull the
        // user's entire history into memory in one request.
        int safeLimit = Math.min(Math.max(limit, 1), MAX_SYNC_LIMIT);
        Instant from = since != null ? since : Instant.EPOCH;

        return notificationRepository.findSince(userId, from, PageRequest.of(0, safeLimit))
                .stream()
                .map(this::mapToDto)
                .toList();
    }

    @Override
    @Transactional
    public NotificationDto markAsRead(String notificationId, String userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));

        if (userId != null && !userId.isBlank() 
                && !com.railconnect.common.context.UserContext.isAdmin() 
                && !com.railconnect.common.context.UserContext.isSupport()
                && !notification.getUserId().equals(userId)) {
            throw new com.railconnect.common.exception.ForbiddenException("Access denied: You do not own this notification");
        }

        notification.setRead(true);
        Notification saved = notificationRepository.save(notification);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public int markAllAsRead(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        int updatedCount = notificationRepository.markAllAsReadByUserId(userId);
        log.info(">> [NOTIFICATION] Marked all {} unread notifications as read for user='{}'", updatedCount, userId);
        return updatedCount;
    }

    @Override
    @Transactional
    public int clearReadNotifications(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        int deletedCount = notificationRepository.deleteReadNotificationsByUserId(userId);
        log.info(">> [NOTIFICATION] Cleared {} read notifications for user='{}'", deletedCount, userId);
        return deletedCount;
    }

    @Override
    @Transactional
    public int clearAllNotifications(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        int deletedCount = notificationRepository.deleteAllByUserId(userId);
        log.info(">> [NOTIFICATION] Cleared all {} notifications for user='{}'", deletedCount, userId);
        return deletedCount;
    }

    @Override
    @Transactional
    public void deleteNotification(String notificationId, String userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));

        if (userId != null && !userId.isBlank() 
                && !com.railconnect.common.context.UserContext.isAdmin() 
                && !com.railconnect.common.context.UserContext.isSupport()
                && !notification.getUserId().equals(userId)) {
            throw new com.railconnect.common.exception.ForbiddenException("Access denied: You do not own this notification");
        }

        notificationRepository.delete(notification);
        log.info(">> [NOTIFICATION] Deleted notification id='{}' for user='{}'", notificationId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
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
