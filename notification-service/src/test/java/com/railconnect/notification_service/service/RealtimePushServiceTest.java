package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;
import com.railconnect.notification_service.realtime.DeliveryResult;
import com.railconnect.notification_service.realtime.RealtimeEnvelope;
import com.railconnect.notification_service.realtime.WebSocketSessionRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.SessionConnectedEvent;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RealtimePushServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private WebSocketSessionRegistry sessionRegistry;
    private RealtimePushServiceImpl pushService;

    @BeforeEach
    void setUp() {
        sessionRegistry = new WebSocketSessionRegistry();
        pushService = new RealtimePushServiceImpl(messagingTemplate, sessionRegistry);
    }

    /** Registers a live session for a user so the presence check passes. */
    private void connectUser(String userId, String sessionId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(
                org.springframework.messaging.simp.stomp.StompCommand.CONNECT);
        accessor.setSessionId(sessionId);
        accessor.setUser(new com.railconnect.notification_service.security.StompPrincipal(userId, userId + "@test.local", null));
        sessionRegistry.onConnected(new SessionConnectedEvent(this, MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders())));
    }

    @Test
    void testSendPrivateNotificationToOnlineUser() {
        connectUser("user-1", "sess-1");
        Map<String, Object> payload = Map.of("pnr", "1234567890", "status", "CONFIRMED");

        DeliveryResult result = pushService.sendPrivateNotification("user-1", payload);

        assertThat(result.delivered()).isTrue();
        assertThat(result.onlineUsers()).isEqualTo(1);
        assertThat(result.destination()).isEqualTo("/queue/notifications");

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, times(1)).convertAndSendToUser(eq("user-1"), eq("/queue/notifications"), captor.capture());

        // The frame must be wrapped in an envelope so the client can dedupe and track its cursor.
        assertThat(captor.getValue()).isInstanceOf(RealtimeEnvelope.class);
        RealtimeEnvelope envelope = (RealtimeEnvelope) captor.getValue();
        assertThat(envelope.eventType()).isEqualTo(RealtimeEnvelope.TYPE_NOTIFICATION);
        assertThat(envelope.sequence()).isEqualTo(1L);
        assertThat(envelope.payload()).isEqualTo(payload);
    }

    /**
     * The central efficiency property: pushing to a user with no live session is pure waste,
     * so it must be skipped rather than handed to the broker.
     */
    @Test
    void testPrivatePushIsSkippedWhenUserOffline() {
        DeliveryResult result = pushService.sendPrivateNotification("ghost-user", Map.of("x", "y"));

        assertThat(result.delivered()).isFalse();
        assertThat(result.wasOffline()).isTrue();
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any(Object.class));
    }

    /** The cursor must advance even for dropped frames, so the client can detect the gap. */
    @Test
    void testSequenceAdvancesAcrossDroppedFrames() {
        DeliveryResult first = pushService.sendPrivateNotification("user-2", Map.of("n", 1));
        DeliveryResult second = pushService.sendPrivateNotification("user-2", Map.of("n", 2));

        assertThat(first.wasOffline()).isTrue();
        assertThat(second.wasOffline()).isTrue();
        assertThat(second.sequence()).isGreaterThan(first.sequence());
        assertThat(pushService.currentSequence("user-2")).isEqualTo(second.sequence());
        assertThat(pushService.missedSince("user-2", 0)).isEqualTo(2L);
    }

    @Test
    void testSequenceIsIsolatedPerUser() {
        connectUser("user-a", "sess-a");
        connectUser("user-b", "sess-b");

        pushService.sendPrivateNotification("user-a", Map.of("n", 1));
        pushService.sendPrivateNotification("user-a", Map.of("n", 2));
        DeliveryResult b = pushService.sendPrivateNotification("user-b", Map.of("n", 1));

        // A per-user cursor must not be inflated by another user's traffic.
        assertThat(b.sequence()).isEqualTo(1L);
        assertThat(pushService.currentSequence("user-a")).isEqualTo(2L);
    }

    @Test
    void testMultipleSessionsForSameUserAreCounted() {
        connectUser("user-3", "sess-1");
        connectUser("user-3", "sess-2");

        assertThat(pushService.isUserOnline("user-3")).isTrue();
        assertThat(pushService.sessionCount("user-3")).isEqualTo(2);

        DeliveryResult result = pushService.sendPrivateNotification("user-3", Map.of("n", 1));
        assertThat(result.onlineUsers()).isEqualTo(2);
    }

    @Test
    void testSendPrivateInsight() {
        connectUser("user-1", "sess-1");
        Map<String, Object> payload = Map.of("recommendation", "Take train 12951");

        pushService.sendPrivateInsight("user-1", payload);

        verify(messagingTemplate, times(1)).convertAndSendToUser(eq("user-1"), eq("/queue/insights"), any(Object.class));
    }

    @Test
    void testMissingUserIdIsRejectedWithoutThrowing() {
        DeliveryResult result = pushService.sendPrivateNotification(null, Map.of("n", 1));

        assertThat(result.delivered()).isFalse();
        assertThat(result.reason()).isEqualTo("MISSING_USER_ID");
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any(Object.class));
    }

    @Test
    void testBroadcastTrainUpdateHitsGlobalAndPerTrainTopics() {
        Map<String, Object> payload = Map.of("trainNumber", "12951", "delayMins", 10);

        pushService.broadcastTrainUpdate("12951", payload);

        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/train-updates"), any(Object.class));
        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/trains/12951"), any(Object.class));
    }

    @Test
    void testBroadcastAnnouncement() {
        RealtimePushMessage message = RealtimePushMessage.broadcast("ANNOUNCEMENT", "Platform Update", "Platform 3 under maintenance", "WARNING", null);

        DeliveryResult result = pushService.broadcastAnnouncement(message);

        assertThat(result.delivered()).isTrue();
        verify(messagingTemplate, times(1)).convertAndSend(eq("/topic/announcements"), any(Object.class));
    }

    /**
     * A broker failure must be contained: the notification is already persisted, so the caller's
     * transaction must not be aborted by a real-time delivery problem.
     */
    @Test
    void testBrokerFailureIsContainedAndReported() {
        connectUser("user-4", "sess-4");
        org.mockito.Mockito.doThrow(new IllegalStateException("broker down"))
                .when(messagingTemplate).convertAndSendToUser(any(), any(), any(Object.class));

        DeliveryResult result = pushService.sendPrivateNotification("user-4", Map.of("n", 1));

        assertThat(result.delivered()).isFalse();
        assertThat(result.reason()).isEqualTo("BROKER_ERROR");
    }
}
