package com.railconnect.train_catalog_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class InventoryEventProducer implements InventoryEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InventoryEventProducer.class);
    private static final String SOURCE = "train-catalog-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public InventoryEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishSeatHeld(String holdReference, Object payload) {
        publish("SeatHeld", holdReference, payload);
    }

    @Override
    public void publishSeatReleased(String holdReference, Object payload) {
        publish("SeatReleased", holdReference, payload);
    }

    @Override
    public void publishSeatConfirmed(String pnr, Object payload) {
        publish("SeatConfirmed", pnr, payload);
    }

    @Override
    public void publishRACPromoted(String pnr, Object payload) {
        publish("RACPromoted", pnr, payload);
    }

    @Override
    public void publishWaitlistPromoted(String pnr, Object payload) {
        publish("WaitlistPromoted", pnr, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.INVENTORY_EVENTS, aggregateId, envelope);
                log.info("Published event {} for aggregateId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for aggregateId={}", eventType, aggregateId, ex);
        }
    }
}
