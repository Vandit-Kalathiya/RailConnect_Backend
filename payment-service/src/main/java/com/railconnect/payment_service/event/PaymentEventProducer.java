package com.railconnect.payment_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventProducer implements PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);
    private static final String SOURCE = "payment-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public PaymentEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishPaymentInitiated(String paymentId, Object payload) {
        publish("PaymentInitiated", paymentId, payload);
    }

    @Override
    public void publishPaymentSucceeded(String pnr, Object payload) {
        publish("PaymentSucceeded", pnr, payload);
    }

    @Override
    public void publishPaymentFailed(String pnr, Object payload) {
        publish("PaymentFailed", pnr, payload);
    }

    @Override
    public void publishRefundInitiated(String refundId, Object payload) {
        publish("RefundInitiated", refundId, payload);
    }

    @Override
    public void publishRefundCompleted(String refundId, Object payload) {
        publish("RefundCompleted", refundId, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.PAYMENT_EVENTS, aggregateId, envelope);
                log.info("Published event {} for aggregateId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for aggregateId={}", eventType, aggregateId, ex);
        }
    }
}
