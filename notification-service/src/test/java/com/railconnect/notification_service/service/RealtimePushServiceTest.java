package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Map;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RealtimePushServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private RealtimePushServiceImpl pushService;

    @BeforeEach
    void setUp() {
        pushService = new RealtimePushServiceImpl(messagingTemplate);
    }

    @Test
    void testSendPrivateNotification() {
        Map<String, Object> payload = Map.of("pnr", "1234567890", "status", "CONFIRMED");
        pushService.sendPrivateNotification("user-1", payload);

        verify(messagingTemplate, times(1)).convertAndSendToUser(eq("user-1"), eq("/queue/notifications"), eq((Object) payload));
    }

    @Test
    void testSendPrivateInsight() {
        Map<String, Object> payload = Map.of("recommendation", "Take train 12951");
        pushService.sendPrivateInsight("user-1", payload);

        verify(messagingTemplate, times(1)).convertAndSendToUser(eq("user-1"), eq("/queue/insights"), eq((Object) payload));
    }

    @Test
    void testBroadcastTrainUpdate() {
        Map<String, Object> payload = Map.of("trainNumber", "12951", "delayMins", 10);
        pushService.broadcastTrainUpdate("12951", payload);

        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/train-updates"), eq((Object) payload));
        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/trains/12951"), eq((Object) payload));
    }

    @Test
    void testBroadcastAnnouncement() {
        RealtimePushMessage message = RealtimePushMessage.broadcast("ANNOUNCEMENT", "Platform Update", "Platform 3 under maintenance", "WARNING", null);
        pushService.broadcastAnnouncement(message);

        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/announcements"), eq((Object) message));
    }
}
