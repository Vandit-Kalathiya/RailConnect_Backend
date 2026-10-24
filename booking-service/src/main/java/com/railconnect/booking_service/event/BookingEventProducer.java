package com.railconnect.booking_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class BookingEventProducer implements BookingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingEventProducer.class);
    private static final String SOURCE = "booking-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public BookingEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishBookingCreated(String pnr, Object payload) {
        publish("BookingCreated", pnr, payload);
    }

    @Override
    public void publishBookingConfirmed(String pnr, Object payload) {
        publish("BookingConfirmed", pnr, payload);
    }

    @Override
    public void publishBookingCancelled(String pnr, Object payload) {
        publish("BookingCancelled", pnr, payload);
    }

    @Override
    public void publishBookingExpired(String pnr, Object payload) {
        publish("BookingExpired", pnr, payload);
    }

    @Override
    public void publishTatkalBookingOpened(String trainId, Object payload) {
        publish("TatkalBookingOpened", trainId, payload);
    }

    @Override
    public void publishDepartureReminder(String pnr, Object payload) {
        publish("DepartureReminder", pnr, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.BOOKING_EVENTS, aggregateId, envelope);
                log.info("Published event {} for pnr/aggregateId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for aggregateId={}", eventType, aggregateId, ex);
        }
    }
}
