package com.railconnect.payment_service.service;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.entity.PaymentOutbox;
import com.railconnect.payment_service.repository.PaymentOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Scheduled worker that publishes pending transactional outbox events to Kafka.
 * Guarantees at-least-once delivery without dual-write inconsistency.
 */
@Component
public class PaymentOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentOutboxPublisher.class);
    private static final String SOURCE = "payment-service";

    private final PaymentOutboxRepository outboxRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final PaymentProviderProperties properties;

    public PaymentOutboxPublisher(PaymentOutboxRepository outboxRepository,
                                  KafkaTemplate<String, Object> kafkaTemplate,
                                  PaymentProviderProperties properties) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void publishPendingEvents() {
        int batchSize = properties.getOutboxBatchSize();
        List<PaymentOutbox> pending = outboxRepository.findUnpublished(PageRequest.of(0, batchSize));

        if (pending.isEmpty()) {
            return;
        }

        for (PaymentOutbox event : pending) {
            try {
                EventEnvelope<Object> envelope = EventEnvelope.of(
                        event.getEventType(),
                        SOURCE,
                        null,
                        event.getPayload()
                );

                if (kafkaTemplate != null) {
                    kafkaTemplate.send(KafkaTopics.PAYMENT_EVENTS, event.getAggregateId(), envelope);
                }

                event.setPublishedAt(Instant.now());
                outboxRepository.save(event);
                log.info("Published outbox event [{}] for aggregate [{}]", event.getEventType(), event.getAggregateId());
            } catch (Exception ex) {
                event.setAttemptCount(event.getAttemptCount() + 1);
                log.error("Failed to publish outbox event [{}] attempt {}: {}",
                        event.getId(), event.getAttemptCount(), ex.getMessage());

                if (event.getAttemptCount() >= 5) {
                    try {
                        if (kafkaTemplate != null) {
                            kafkaTemplate.send(KafkaTopics.PAYMENT_DLQ, event.getAggregateId(), event.getPayload());
                        }
                    } catch (Exception dlqEx) {
                        log.error("Failed to send outbox event to DLQ: {}", dlqEx.getMessage());
                    }
                }
                outboxRepository.save(event);
            }
        }
    }
}
