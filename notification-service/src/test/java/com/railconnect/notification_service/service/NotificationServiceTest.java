package com.railconnect.notification_service.service;

import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.entity.Notification;
import com.railconnect.notification_service.event.NotificationEventPublisher;
import com.railconnect.notification_service.repository.DeviceTokenRepository;
import com.railconnect.notification_service.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private DeviceTokenRepository deviceTokenRepository;

    @Mock
    private NotificationTemplateEngine templateEngine;

    @Mock
    private NotificationEventPublisher eventPublisher;

    @Mock
    private EmailService emailService;

    @Mock
    private RealtimePushService realtimePushService;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    private Notification sampleNotification;

    @BeforeEach
    void setUp() {
        sampleNotification = new Notification(
                "notif-1", "user-1", "BOOKING_CONFIRMATION", "EMAIL",
                "user@railconnect.com", "Booking Confirmation", "Your booking is confirmed.", "SENT"
        );
    }

    @Test
    void testSendNotificationSuccess() {
        Map<String, Object> params = new HashMap<>();
        params.put("pnr", "2849102847");
        SendNotificationRequest request = new SendNotificationRequest(
                "user-1", "BOOKING_CONFIRMATION", "EMAIL", "user@railconnect.com",
                "Booking Confirmation", params
        );

        when(templateEngine.render(eq("BOOKING_CONFIRMATION"), any())).thenReturn("Your booking is confirmed.");
        when(notificationRepository.save(any(Notification.class))).thenReturn(sampleNotification);

        NotificationDto dto = notificationService.sendNotification(request);

        assertNotNull(dto);
        assertEquals("user-1", dto.getUserId());
        assertEquals("SENT", dto.getStatus());
        verify(realtimePushService, times(1)).sendPrivateNotification(eq("user-1"), any());
        verify(eventPublisher, times(1)).publishNotificationSent(eq("notif-1"), any());
    }

    @Test
    void testMarkAsRead() {
        when(notificationRepository.findById("notif-1")).thenReturn(Optional.of(sampleNotification));
        when(notificationRepository.save(any(Notification.class))).thenReturn(sampleNotification);

        NotificationDto result = notificationService.markAsRead("notif-1", "user-1");

        assertNotNull(result);
        assertTrue(sampleNotification.isRead());
    }

    @Test
    void testMarkAllAsRead() {
        when(notificationRepository.markAllAsReadByUserId("user-1")).thenReturn(5);

        int count = notificationService.markAllAsRead("user-1");

        assertEquals(5, count);
        verify(notificationRepository, times(1)).markAllAsReadByUserId("user-1");
    }

    @Test
    void testClearReadNotifications() {
        when(notificationRepository.deleteReadNotificationsByUserId("user-1")).thenReturn(3);

        int count = notificationService.clearReadNotifications("user-1");

        assertEquals(3, count);
        verify(notificationRepository, times(1)).deleteReadNotificationsByUserId("user-1");
    }

    @Test
    void testDeleteNotification() {
        when(notificationRepository.findById("notif-1")).thenReturn(Optional.of(sampleNotification));

        notificationService.deleteNotification("notif-1", "user-1");

        verify(notificationRepository, times(1)).delete(sampleNotification);
    }

    @Test
    void testSendNotificationSuppressesDuplicateWithinDedupeWindow() {
        Notification recentNotification = new Notification(
                "notif-recent", "user-1", "GENERIC", "IN_APP",
                "user@railconnect.com", "Welcome to RailConnect - Login Successful", "Logged in", "SENT"
        );
        recentNotification.setCreatedAt(Instant.now().minusSeconds(2));

        SendNotificationRequest request = new SendNotificationRequest(
                "user-1", "GENERIC", "IN_APP", "user@railconnect.com",
                "Welcome to RailConnect - Login Successful", Map.of()
        );

        when(templateEngine.render(eq("GENERIC"), any())).thenReturn("Logged in");
        when(notificationRepository.findFirstByUserIdAndSubjectOrderByCreatedAtDesc(
                "user-1", "Welcome to RailConnect - Login Successful"))
                .thenReturn(Optional.of(recentNotification));

        NotificationDto dto = notificationService.sendNotification(request);

        assertNotNull(dto);
        assertEquals("notif-recent", dto.getId());
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(realtimePushService, never()).sendPrivateNotification(any(), any());
    }

    @Test
    void testSendNotificationAllowsSameSubjectAfterDedupeWindow() {
        Notification oldNotification = new Notification(
                "notif-old", "user-1", "GENERIC", "IN_APP",
                "user@railconnect.com", "Welcome to RailConnect - Login Successful", "Logged in earlier", "SENT"
        );
        oldNotification.setCreatedAt(Instant.now().minusSeconds(60));

        Notification newNotification = new Notification(
                "notif-new", "user-1", "GENERIC", "IN_APP",
                "user@railconnect.com", "Welcome to RailConnect - Login Successful", "Logged in now", "SENT"
        );

        SendNotificationRequest request = new SendNotificationRequest(
                "user-1", "GENERIC", "IN_APP", "user@railconnect.com",
                "Welcome to RailConnect - Login Successful", Map.of()
        );

        when(templateEngine.render(eq("GENERIC"), any())).thenReturn("Logged in now");
        when(notificationRepository.findFirstByUserIdAndSubjectOrderByCreatedAtDesc(
                "user-1", "Welcome to RailConnect - Login Successful"))
                .thenReturn(Optional.of(oldNotification));
        when(notificationRepository.save(any(Notification.class))).thenReturn(newNotification);

        NotificationDto dto = notificationService.sendNotification(request);

        assertNotNull(dto);
        assertEquals("notif-new", dto.getId());
        verify(notificationRepository, times(1)).save(any(Notification.class));
        verify(realtimePushService, times(1)).sendPrivateNotification(eq("user-1"), any());
        verify(eventPublisher, times(1)).publishNotificationSent(eq("notif-new"), any());
    }
}
