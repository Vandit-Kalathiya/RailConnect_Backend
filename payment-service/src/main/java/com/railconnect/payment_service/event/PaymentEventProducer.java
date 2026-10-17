package com.railconnect.payment_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes payment domain events to Kafka.
 * Used by {@link com.railconnect.payment_service.service.PaymentOrchestrationService},
 * {@link com.railconnect.payment_service.service.RefundOrchestrator}, and
 * {@link com.railconnect.payment_service.service.WebhookIngestionService} via direct injection.
 */
@Component
public class PaymentEventProducer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);
    private static final String SOURCE = "payment-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public PaymentEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishPaymentInitiated(String paymentId, Object payload) {
        publish("PaymentInitiated", paymentId, payload);
    }

    public void publishPaymentSucceeded(String pnr, Object payload) {
        publish("PaymentSucceeded", pnr, payload);
    }

    public void publishPaymentFailed(String pnr, Object payload) {
        publish("PaymentFailed", pnr, payload);
    }

    public void publishRefundInitiated(String refundId, Object payload) {
        publish("RefundInitiated", refundId, payload);
    }

    public void publishRefundCompleted(String refundId, Object payload) {
        publish("RefundCompleted", refundId, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.PAYMENT_EVENTS, aggregateId, envelope);
                log.info("Published event {} for aggregateId={} [correlationId={}]",
                        eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for aggregateId={}", eventType, aggregateId, ex);
        }
    }
}
