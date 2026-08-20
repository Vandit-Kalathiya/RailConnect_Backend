package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class RealtimePushServiceImpl implements RealtimePushService {

    private static final Logger log = LoggerFactory.getLogger(RealtimePushServiceImpl.class);

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimePushServiceImpl(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    public void sendPrivateNotification(String userId, Object payload) {
        if (userId == null || userId.isBlank()) {
            log.warn(">> [WS PUSH WARN] Cannot push private notification without userId");
            return;
        }
        log.info(">> [WS PUSH] Pushing private notification to user '{}' at destination '/queue/notifications'", userId);
        messagingTemplate.convertAndSendToUser(userId, "/queue/notifications", payload);
    }

    @Override
    public void sendPrivateInsight(String userId, Object payload) {
        if (userId == null || userId.isBlank()) {
            log.warn(">> [WS PUSH WARN] Cannot push private insight without userId");
            return;
        }
        log.info(">> [WS PUSH] Pushing AI insight to user '{}' at destination '/queue/insights'", userId);
        messagingTemplate.convertAndSendToUser(userId, "/queue/insights", payload);
    }

    @Override
    public void sendPrivateBookingUpdate(String userId, Object payload) {
        if (userId == null || userId.isBlank()) {
            log.warn(">> [WS PUSH WARN] Cannot push booking update without userId");
            return;
        }
        log.info(">> [WS PUSH] Pushing booking update to user '{}' at destination '/queue/bookings'", userId);
        messagingTemplate.convertAndSendToUser(userId, "/queue/bookings", payload);
    }

    @Override
    public void sendPrivatePaymentUpdate(String userId, Object payload) {
        if (userId == null || userId.isBlank()) {
            log.warn(">> [WS PUSH WARN] Cannot push payment update without userId");
            return;
        }
        log.info(">> [WS PUSH] Pushing payment update to user '{}' at destination '/queue/payments'", userId);
        messagingTemplate.convertAndSendToUser(userId, "/queue/payments", payload);
    }

    @Override
    public void broadcastInsight(Object payload) {
        log.info(">> [WS PUSH] Broadcasting AI insight to destination '/topic/insights'");
        messagingTemplate.convertAndSend("/topic/insights", payload);
    }

    @Override
    public void broadcastTrainUpdate(String trainNumber, Object payload) {
        log.info(">> [WS PUSH] Broadcasting train live update for train '{}' to '/topic/train-updates' and '/topic/trains/{}'",
                trainNumber, trainNumber);
        messagingTemplate.convertAndSend("/topic/train-updates", payload);
        if (trainNumber != null && !trainNumber.isBlank()) {
            messagingTemplate.convertAndSend("/topic/trains/" + trainNumber, payload);
        }
    }

    @Override
    public void broadcastAnnouncement(RealtimePushMessage message) {
        log.info(">> [WS PUSH] Broadcasting announcement to destination '/topic/announcements': '{}'", message.getTitle());
        messagingTemplate.convertAndSend("/topic/announcements", message);
    }

    @Override
    public void broadcastAlert(RealtimePushMessage message) {
        log.info(">> [WS PUSH] Broadcasting alert to destination '/topic/alerts': '{}'", message.getTitle());
        messagingTemplate.convertAndSend("/topic/alerts", message);
    }
}
