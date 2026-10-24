package com.railconnect.train_catalog_service.event;

import com.railconnect.common.event.EventEnvelope;
import com.railconnect.train_catalog_service.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

/**
 * Consumes {@code booking.events} to return cancelled or expired inventory to the pool.
 *
 * <p>Messages are published as {@link EventEnvelope}, which is the type the consumer factory is
 * configured to deserialize into. Declaring the parameter as {@code Map} instead caused every
 * message to fail conversion and be dropped before this method ever ran, so cancellations never
 * released seats.
 */
@Component
public class InventoryBookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(InventoryBookingEventConsumer.class);

    private final InventoryService inventoryService;

    public InventoryBookingEventConsumer(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @KafkaListener(topics = "booking.events", groupId = "train-catalog-booking-group")
    public void handleBookingEvents(EventEnvelope<?> event) {
        if (event == null) {
            return;
        }

        String eventType = event.getEventType();
        log.info("Received booking event: {}", eventType);

        Map<?, ?> payload = asMap(event.getPayload());
        if (payload == null) {
            log.debug("Booking event {} carried no readable payload", eventType);
            return;
        }

        if ("BookingCancelled".equalsIgnoreCase(eventType)) {
            handleCancellation(payload);
        } else if ("BookingExpired".equalsIgnoreCase(eventType)) {
            handleExpiry(payload);
        }
    }

    private void handleCancellation(Map<?, ?> payload) {
        String trainId = asString(payload.get("trainId"));
        String travelDateStr = asString(payload.get("travelDate"));
        String travelClass = asString(payload.get("travelClass"));

        if (trainId == null || travelDateStr == null || travelClass == null) {
            log.warn("BookingCancelled event missing trainId/travelDate/travelClass; skipping seat release");
            return;
        }

        int seatCount = 1;
        Object seatCountValue = payload.get("seatCount");
        if (seatCountValue instanceof Number number) {
            seatCount = number.intValue();
        } else if (seatCountValue != null) {
            try {
                seatCount = Integer.parseInt(String.valueOf(seatCountValue));
            } catch (NumberFormatException e) {
                log.warn("Unparseable seatCount '{}'; defaulting to 1", seatCountValue);
            }
        }

        try {
            LocalDate travelDate = LocalDate.parse(travelDateStr);
            inventoryService.processSeatCancellation(trainId, travelDate, travelClass, seatCount);
        } catch (Exception e) {
            // Rethrow so the container's error handler can retry or route to the DLQ rather than
            // silently losing the seat release.
            log.error("Failed to release {} seat(s) for train {} on {}: {}",
                    seatCount, trainId, travelDateStr, e.getMessage());
            throw e;
        }
    }

    private void handleExpiry(Map<?, ?> payload) {
        String holdRef = asString(payload.get("holdReference"));
        if (holdRef == null) {
            return;
        }
        try {
            inventoryService.releaseSeatHold(holdRef);
        } catch (Exception e) {
            log.error("Failed to release seat hold {}: {}", holdRef, e.getMessage());
            throw e;
        }
    }

    /** The envelope's payload arrives as a deserialized map, since its generic type is erased. */
    private Map<?, ?> asMap(Object payload) {
        return payload instanceof Map<?, ?> map ? map : null;
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }
}
