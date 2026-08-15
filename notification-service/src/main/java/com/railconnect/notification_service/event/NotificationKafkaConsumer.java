package com.railconnect.notification_service.event;

import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.service.NotificationService;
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

    public NotificationKafkaConsumer(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @KafkaListener(topics = "booking.events", groupId = "notification-booking-group")
    public void handleBookingEvents(Map<String, Object> event) {
        String eventType = (String) event.get("eventType");
        log.info("Notification received booking event: {}", eventType);

        Map<?, ?> payload = (Map<?, ?>) event.get("payload");
        if (payload != null && payload.get("userId") != null) {
            String userId = (String) payload.get("userId");
            String pnr = (String) payload.get("pnr");

            Map<String, Object> params = new HashMap<>();
            params.put("pnr", pnr);
            params.put("trainNumber", payload.get("trainNumber"));
            params.put("totalFare", payload.get("totalFare"));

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
            }
        }
    }

    @KafkaListener(topics = "payment.events", groupId = "notification-payment-group")
    public void handlePaymentEvents(Map<String, Object> event) {
        String eventType = (String) event.get("eventType");
        log.info("Notification received payment event: {}", eventType);

        Map<?, ?> payload = (Map<?, ?>) event.get("payload");
        if (payload != null && payload.get("userId") != null && "PaymentSucceeded".equalsIgnoreCase(eventType)) {
            String userId = (String) payload.get("userId");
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
