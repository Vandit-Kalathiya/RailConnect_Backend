package com.railconnect.notification_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.auth.AuthEventPayload;
import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.service.NotificationService;
import com.railconnect.notification_service.service.RealtimePushService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class NotificationKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationKafkaConsumer.class);

    private final NotificationService notificationService;
    private final RealtimePushService realtimePushService;
    private final ObjectMapper objectMapper;

    public NotificationKafkaConsumer(NotificationService notificationService,
                                   RealtimePushService realtimePushService,
                                   ObjectMapper objectMapper) {
        this.notificationService = notificationService;
        this.realtimePushService = realtimePushService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.BOOKING_EVENTS, groupId = "notification-booking-group")
    public void handleBookingEvents(EventEnvelope<?> envelope) {
        String eventType = envelope.getEventType();
        log.info(">> [KAFKA CONSUMER] Consumed booking event: '{}' (Event ID: '{}', Correlation ID: '{}')",
                eventType, envelope.getEventId(), envelope.getCorrelationId());

        Object rawPayload = envelope.getPayload();
        if (rawPayload != null) {
            Map<?, ?> payload = (rawPayload instanceof Map<?, ?> map)
                    ? map
                    : objectMapper.convertValue(rawPayload, Map.class);

            String userId = (String) payload.get("userId");
            String pnr = (String) payload.get("pnr");

            Map<String, Object> params = new HashMap<>();
            params.put("pnr", pnr);
            params.put("trainNumber", payload.get("trainNumber"));
            params.put("trainName", payload.get("trainName"));
            params.put("originStationCode", payload.get("originStationCode"));
            params.put("destinationStationCode", payload.get("destinationStationCode"));
            params.put("travelDate", payload.get("travelDate"));
            params.put("departureTime", payload.get("departureTime"));
            params.put("travelClass", payload.get("travelClass"));
            params.put("totalFare", payload.get("totalFare"));
            params.put("passengers", payload.get("passengers"));

            // Push real-time booking update over WebSocket
            if (userId != null && !userId.isBlank()) {
                Map<String, Object> wsPayload = new HashMap<>(payload.size());
                payload.forEach((k, v) -> wsPayload.put(String.valueOf(k), v));
                wsPayload.put("eventType", eventType);
                realtimePushService.sendPrivateBookingUpdate(userId, wsPayload);
            }

            if ("BookingConfirmed".equalsIgnoreCase(eventType)) {
                notificationService.sendNotification(new SendNotificationRequest(
                        userId, "BOOKING_CONFIRMATION", "EMAIL", "user@railconnect.com",
                        "Booking Confirmation - PNR: " + pnr, params
                ));
            } else if ("BookingCancelled".equalsIgnoreCase(eventType)) {
                params.put("refundAmount", payload.get("refundAmount"));
                notificationService.sendNotification(new SendNotificationRequest(
                        userId, "BOOKING_CANCELLED", "EMAIL", "user@railconnect.com",
                        "Booking Cancellation - PNR: " + pnr, params
                ));
            } else if ("DepartureReminder".equalsIgnoreCase(eventType) || "TrainDepartureAlert".equalsIgnoreCase(eventType)) {
                notificationService.sendNotification(new SendNotificationRequest(
                        userId, "DEPARTURE_REMINDER", "EMAIL", "user@railconnect.com",
                        "Upcoming Departure Alert - Train " + payload.get("trainNumber") + " (PNR: " + pnr + ")", params
                ));
            }
        }
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_EVENTS, groupId = "notification-payment-group")
    public void handlePaymentEvents(EventEnvelope<?> envelope) {
        String eventType = envelope.getEventType();
        log.info(">> [KAFKA CONSUMER] Consumed payment event: '{}' (Event ID: '{}', Correlation ID: '{}')",
                eventType, envelope.getEventId(), envelope.getCorrelationId());

        Object rawPayload = envelope.getPayload();
        if (rawPayload != null) {
            Map<?, ?> payload = (rawPayload instanceof Map<?, ?> map)
                    ? map
                    : objectMapper.convertValue(rawPayload, Map.class);

            String userId = (String) payload.get("userId");
            if (userId != null) {
                // Push real-time payment update over WebSocket
                Map<String, Object> wsPayload = new HashMap<>(payload.size());
                payload.forEach((k, v) -> wsPayload.put(String.valueOf(k), v));
                wsPayload.put("eventType", eventType);
                realtimePushService.sendPrivatePaymentUpdate(userId, wsPayload);

                if ("PaymentSucceeded".equalsIgnoreCase(eventType)) {
                    String pnr = (String) payload.get("pnr");
                    Map<String, Object> params = new HashMap<>();
                    params.put("pnr", pnr);
                    params.put("amount", payload.get("amount"));
                    params.put("paymentGateway", payload.get("paymentGateway"));
                    params.put("paymentId", payload.get("id"));

                    notificationService.sendNotification(new SendNotificationRequest(
                            userId, "PAYMENT_RECEIPT", "EMAIL", "user@railconnect.com",
                            "Payment Receipt - PNR: " + pnr, params
                    ));
                }
            }
        }
    }

    @KafkaListener(topics = KafkaTopics.AUTH_EVENTS, groupId = "notification-auth-group")
    public void handleAuthEvents(EventEnvelope<?> envelope) {
        String eventType = envelope.getEventType();
        log.info(">> [KAFKA CONSUMER] Consumed auth event: '{}' (Event ID: '{}', Correlation ID: '{}')",
                eventType, envelope.getEventId(), envelope.getCorrelationId());

        Object rawPayload = envelope.getPayload();
        if (rawPayload == null) {
            log.warn(">> [KAFKA CONSUMER WARN] Auth event payload is null, skipping");
            return;
        }

        AuthEventPayload payload;
        if (rawPayload instanceof AuthEventPayload aep) {
            payload = aep;
        } else {
            payload = objectMapper.convertValue(rawPayload, AuthEventPayload.class);
        }

        String userId = payload.getUserId();
        String email = payload.getEmail();
        if (email == null || email.isBlank()) {
            email = "user@railconnect.com";
        }
        log.info(">> [KAFKA CONSUMER] Processing auth event '{}' for userId='{}', email='{}'", eventType, userId, email);

        Map<String, Object> metadata = payload.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
        }

        Map<String, Object> params = new HashMap<>(metadata);
        params.put("email", email);

        if ("USER_REGISTERED".equalsIgnoreCase(eventType)) {
            params.putIfAbsent("title", "Welcome to RailConnect");
            params.putIfAbsent("message", "Your RailConnect account has been created and verified. You can now sign in and book train tickets.");
            notificationService.sendNotification(new SendNotificationRequest(
                    userId,
                    "GENERIC",
                    "EMAIL",
                    email,
                    "Welcome to RailConnect - Account Verified",
                    params
            ));
        } else if ("PASSWORD_RESET_REQUESTED".equalsIgnoreCase(eventType) || "USER_PASSWORD_RESET_REQUESTED".equalsIgnoreCase(eventType)) {
            notificationService.sendNotification(new SendNotificationRequest(
                    userId,
                    "PASSWORD_RESET",
                    "EMAIL",
                    email,
                    "Reset Your RailConnect Password",
                    params
            ));
        } else if ("OTP_REQUESTED".equalsIgnoreCase(eventType) || "USER_OTP_REQUESTED".equalsIgnoreCase(eventType)) {
            String channel = String.valueOf(params.getOrDefault("channel", "EMAIL"));
            String recipient = "SMS".equalsIgnoreCase(channel)
                    ? (payload.getPhoneNumber() != null ? payload.getPhoneNumber() : email)
                    : email;
            notificationService.sendNotification(new SendNotificationRequest(
                    userId,
                    "OTP_REQUESTED",
                    channel,
                    recipient,
                    "Your RailConnect Verification Code",
                    params
            ));
        } else if ("LOGIN_SUCCEEDED".equalsIgnoreCase(eventType)) {
            String ip = payload.getIpAddress() != null ? payload.getIpAddress() : "Unknown IP";
            String device = payload.getUserAgent() != null ? payload.getUserAgent() : "Unknown Device";
            params.put("title", "Login Successful");
            params.put("message", "You successfully signed in to RailConnect from " + ip);
            params.put("ipAddress", ip);
            params.put("deviceInfo", device);

            if (userId != null && !userId.isBlank()) {
                notificationService.sendNotification(new SendNotificationRequest(
                        userId,
                        "GENERIC",
                        "IN_APP",
                        email,
                        "Welcome to RailConnect - Login Successful",
                        params
                ));
            }
        } else if ("USER_LOGGED_OUT".equalsIgnoreCase(eventType)) {
            if (userId != null && !userId.isBlank()) {
                Map<String, Object> logoutPayload = new HashMap<>();
                logoutPayload.put("eventType", "USER_LOGGED_OUT");
                logoutPayload.put("title", "Logged Out");
                logoutPayload.put("content", "You have logged out successfully.");
                logoutPayload.put("message", "You have logged out successfully.");
                logoutPayload.put("timestamp", java.time.Instant.now().toString());
                realtimePushService.sendPrivateNotification(userId, logoutPayload);
            }
        } else if ("PASSWORD_CHANGED".equalsIgnoreCase(eventType) || "PASSWORD_RESET_COMPLETED".equalsIgnoreCase(eventType) || "USER_PASSWORD_RESET_COMPLETED".equalsIgnoreCase(eventType)) {
            params.put("title", "Password Changed");
            params.put("message", "Your RailConnect account password was recently changed. If you did not make this change, please contact support immediately.");
            if (userId != null && !userId.isBlank()) {
                notificationService.sendNotification(new SendNotificationRequest(
                        userId,
                        "GENERIC",
                        "IN_APP",
                        email,
                        "Security Alert - Password Changed",
                        params
                ));
            }
        } else if ("MFA_ENABLED".equalsIgnoreCase(eventType) || "MFA_DISABLED".equalsIgnoreCase(eventType)) {
            boolean enabled = "MFA_ENABLED".equalsIgnoreCase(eventType);
            params.put("title", enabled ? "Two-Factor Authentication Enabled" : "Two-Factor Authentication Disabled");
            params.put("message", enabled ? "Two-factor authentication (MFA) has been successfully activated for your account."
                    : "Two-factor authentication (MFA) has been disabled for your account.");
            if (userId != null && !userId.isBlank()) {
                notificationService.sendNotification(new SendNotificationRequest(
                        userId,
                        "GENERIC",
                        "IN_APP",
                        email,
                        "Security Alert - MFA Status Updated",
                        params
                ));
            }
        }
    }

    @KafkaListener(topics = KafkaTopics.INSIGHT_EVENTS, groupId = "notification-insight-group")
    public void handleInsightEvents(EventEnvelope<?> envelope) {
        String eventType = envelope.getEventType();
        log.info(">> [KAFKA CONSUMER] Consumed insight event: '{}' (Event ID: '{}', Correlation ID: '{}')",
                eventType, envelope.getEventId(), envelope.getCorrelationId());

        Object rawPayload = envelope.getPayload();
        if (rawPayload == null) {
            return;
        }

        InsightEventPayload insightPayload;
        if (rawPayload instanceof InsightEventPayload iep) {
            insightPayload = iep;
        } else {
            insightPayload = objectMapper.convertValue(rawPayload, InsightEventPayload.class);
        }

        if (insightPayload.getUserId() != null && !insightPayload.getUserId().isBlank()) {
            // Push personalized insight to specific user queue: /user/{userId}/queue/insights
            realtimePushService.sendPrivateInsight(insightPayload.getUserId(), insightPayload);
        } else {
            // Broadcast public transit insight / alert: /topic/insights
            realtimePushService.broadcastInsight(insightPayload);
        }
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_EVENTS, groupId = "notification-inventory-group")
    public void handleInventoryEvents(EventEnvelope<?> envelope) {
        String eventType = envelope.getEventType();
        log.info(">> [KAFKA CONSUMER] Consumed inventory/train event: '{}' (Event ID: '{}')",
                eventType, envelope.getEventId());

        Object rawPayload = envelope.getPayload();
        if (rawPayload != null) {
            Map<?, ?> payload = (rawPayload instanceof Map<?, ?> map)
                    ? map
                    : objectMapper.convertValue(rawPayload, Map.class);

            String trainNumber = (String) payload.get("trainNumber");
            realtimePushService.broadcastTrainUpdate(trainNumber, payload);
        }
    }
}
