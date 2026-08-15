package com.railconnect.booking_service.event;

import com.railconnect.booking_service.service.BookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class BookingPaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingPaymentEventConsumer.class);

    private final BookingService bookingService;

    public BookingPaymentEventConsumer(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @KafkaListener(topics = "payment.events", groupId = "booking-service-payment-group")
    public void handlePaymentEvents(Map<String, Object> event) {
        String eventType = (String) event.get("eventType");
        log.info("Received payment event: {}", eventType);

        if ("PaymentSucceeded".equalsIgnoreCase(eventType)) {
            Map<?, ?> payload = (Map<?, ?>) event.get("payload");
            if (payload != null && payload.get("pnr") != null) {
                String pnr = (String) payload.get("pnr");
                String holdRef = (String) payload.get("holdReference");
                @SuppressWarnings("unchecked")
                List<String> seats = (List<String>) payload.get("allocatedSeats");
                String status = (String) payload.get("status");

                bookingService.confirmBooking(pnr, holdRef, seats, status != null ? status : "CONFIRMED");
            }
        }
    }
}
