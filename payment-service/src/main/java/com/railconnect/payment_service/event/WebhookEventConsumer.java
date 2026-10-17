package com.railconnect.payment_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.payment_service.service.WebhookIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Kafka listener that asynchronously processes ingested webhook events.
 */
@Component
public class WebhookEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(WebhookEventConsumer.class);

    private final WebhookIngestionService webhookIngestionService;

    public WebhookEventConsumer(WebhookIngestionService webhookIngestionService) {
        this.webhookIngestionService = webhookIngestionService;
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_WEBHOOK_EVENTS, groupId = "payment-webhook-processors")
    public void onWebhookEvent(String webhookEventId) {
        log.info("Received async webhook processing message for webhookEventId={}", webhookEventId);
        try {
            webhookIngestionService.processWebhookEvent(webhookEventId);
        } catch (Exception ex) {
            log.error("Error processing async webhook event {}: {}", webhookEventId, ex.getMessage(), ex);
        }
    }
}
