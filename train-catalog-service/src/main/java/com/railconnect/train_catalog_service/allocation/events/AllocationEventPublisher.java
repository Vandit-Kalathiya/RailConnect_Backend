package com.railconnect.train_catalog_service.allocation.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class AllocationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AllocationEventPublisher.class);

    private static final String TOPIC_SEAT_ALLOCATED = "allocation.seat.allocated";
    private static final String TOPIC_SEAT_CONFIRMED = "allocation.seat.confirmed";
    private static final String TOPIC_SEAT_RELEASED = "allocation.seat.released";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public AllocationEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishSeatAllocated(SeatAllocatedEvent event) {
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(TOPIC_SEAT_ALLOCATED, event.allocationId(), event);
            }
            log.info("Published SeatAllocatedEvent for allocation {}", event.allocationId());
        } catch (Exception ex) {
            log.warn("Failed to publish SeatAllocatedEvent to Kafka (will rely on transactional outbox / retry): {}", ex.getMessage());
        }
    }

    public void publishReservationConfirmed(SeatReservationConfirmedEvent event) {
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(TOPIC_SEAT_CONFIRMED, event.allocationId(), event);
            }
            log.info("Published SeatReservationConfirmedEvent for allocation {}", event.allocationId());
        } catch (Exception ex) {
            log.warn("Failed to publish SeatReservationConfirmedEvent to Kafka: {}", ex.getMessage());
        }
    }

    public void publishSeatReleased(SeatReleasedEvent event) {
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(TOPIC_SEAT_RELEASED, event.allocationId(), event);
            }
            log.info("Published SeatReleasedEvent for allocation {}", event.allocationId());
        } catch (Exception ex) {
            log.warn("Failed to publish SeatReleasedEvent to Kafka: {}", ex.getMessage());
        }
    }
}
