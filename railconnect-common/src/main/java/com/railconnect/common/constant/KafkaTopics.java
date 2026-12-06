package com.railconnect.common.constant;

public final class KafkaTopics {
    private KafkaTopics() {}

    public static final String AUTH_EVENTS = "auth.events";
    public static final String USER_EVENTS = "user.events";
    public static final String BOOKING_EVENTS = "booking.events";
    public static final String PAYMENT_EVENTS = "payment.events";
    public static final String INVENTORY_EVENTS = "inventory.events";
    public static final String NOTIFICATION_EVENTS = "notification.events";
    public static final String REVIEW_EVENTS = "review.events";
    public static final String FEEDBACK_EVENTS = "feedback.events";
    public static final String INSIGHT_EVENTS = "insight.events";

    public static final String NOTIFICATION_DLQ = "notification.dlq";
    public static final String BOOKING_DLQ = "booking.dlq";
    public static final String PAYMENT_DLQ = "payment.dlq";
    public static final String INSIGHT_DLQ = "insight.dlq";
    public static final String PAYMENT_WEBHOOK_EVENTS = "payment.webhook.events";
}

