package com.railconnect.train_catalog_service.event;

import com.railconnect.train_catalog_service.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

@Component
public class InventoryBookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(InventoryBookingEventConsumer.class);

    private final InventoryService inventoryService;

    public InventoryBookingEventConsumer(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @KafkaListener(topics = "booking.events", groupId = "train-catalog-booking-group")
    public void handleBookingEvents(Map<String, Object> event) {
        String eventType = (String) event.get("eventType");
        log.info("Received booking event: {}", eventType);

        if ("BookingCancelled".equalsIgnoreCase(eventType)) {
            Map<?, ?> payload = (Map<?, ?>) event.get("payload");
            if (payload != null) {
                String trainId = (String) payload.get("trainId");
                String travelDateStr = (String) payload.get("travelDate");
                String travelClass = (String) payload.get("travelClass");
                Number seatCountNum = (Number) payload.get("seatCount");
                int seatCount = seatCountNum != null ? seatCountNum.intValue() : 1;

                if (trainId != null && travelDateStr != null && travelClass != null) {
                    LocalDate travelDate = LocalDate.parse(travelDateStr);
                    inventoryService.processSeatCancellation(trainId, travelDate, travelClass, seatCount);
                }
            }
        } else if ("BookingExpired".equalsIgnoreCase(eventType)) {
            Map<?, ?> payload = (Map<?, ?>) event.get("payload");
            if (payload != null && payload.get("holdReference") != null) {
                String holdRef = (String) payload.get("holdReference");
                inventoryService.releaseSeatHold(holdRef);
            }
        }
    }
}
