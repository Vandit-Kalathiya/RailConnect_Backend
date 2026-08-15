package com.railconnect.notification_service.service;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class NotificationTemplateEngine {

    public String render(String templateName, Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return "Notification for template: " + templateName;
        }

        switch (templateName) {
            case "BOOKING_CONFIRMATION":
                return String.format("Dear %s, your booking with PNR %s on Train %s is CONFIRMED. Total Fare: INR %s. Happy Journey with RailConnect!",
                        params.getOrDefault("name", "Customer"),
                        params.getOrDefault("pnr", "N/A"),
                        params.getOrDefault("trainNumber", "N/A"),
                        params.getOrDefault("totalFare", "N/A"));

            case "PAYMENT_RECEIPT":
                return String.format("Payment of INR %s for PNR %s was successful via %s. Transaction ID: %s.",
                        params.getOrDefault("amount", "0.00"),
                        params.getOrDefault("pnr", "N/A"),
                        params.getOrDefault("paymentGateway", "RailConnect Pay"),
                        params.getOrDefault("paymentId", "N/A"));

            case "RAC_PROMOTION":
                return String.format("Great news! Your RAC ticket for PNR %s has been PROMOTED to CONFIRMED berth on Train %s.",
                        params.getOrDefault("pnr", "N/A"),
                        params.getOrDefault("trainNumber", "N/A"));

            case "WAITLIST_UPDATE":
                return String.format("Status Update: Your waitlisted ticket for PNR %s is now PROMOTED to RAC.",
                        params.getOrDefault("pnr", "N/A"));

            case "BOOKING_CANCELLED":
                return String.format("Your booking with PNR %s has been CANCELLED. Refund of INR %s is initiated.",
                        params.getOrDefault("pnr", "N/A"),
                        params.getOrDefault("refundAmount", "0.00"));

            default:
                StringBuilder sb = new StringBuilder("Notification [").append(templateName).append("]: ");
                params.forEach((k, v) -> sb.append(k).append("=").append(v).append(" "));
                return sb.toString();
        }
    }
}
