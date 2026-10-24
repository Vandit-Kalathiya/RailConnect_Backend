package com.railconnect.booking_service.event;

import com.railconnect.common.event.EventEnvelope;
import com.railconnect.booking_service.service.BookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Confirms a booking once its payment succeeds.
 *
 * <p>Messages are published as {@link EventEnvelope}, which is the type the consumer factory is
 * configured to deserialize into. Declaring the parameter as {@code Map} instead caused every
 * message to fail conversion and be dropped before this method ever ran, so a paid booking was
 * never confirmed.
 */
@Component
public class BookingPaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingPaymentEventConsumer.class);

    private final BookingService bookingService;

    public BookingPaymentEventConsumer(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @KafkaListener(topics = "payment.events", groupId = "booking-service-payment-group")
    public void handlePaymentEvents(EventEnvelope<?> event) {
        if (event == null) {
            return;
        }

        String eventType = event.getEventType();
        log.info("Received payment event: {}", eventType);

        if (!"PaymentSucceeded".equalsIgnoreCase(eventType)) {
            return;
        }

        Map<?, ?> payload = asMap(event.getPayload());
        if (payload == null) {
            log.warn("PaymentSucceeded event carried no readable payload; booking not confirmed");
            return;
        }

        String pnr = asString(payload.get("pnr"));
        if (pnr == null || pnr.isBlank()) {
            log.warn("PaymentSucceeded event carried no PNR; booking not confirmed");
            return;
        }

        String holdRef = asString(payload.get("holdReference"));
        String status = asString(payload.get("status"));
        List<String> seats = asStringList(payload.get("allocatedSeats"));

        bookingService.confirmBooking(pnr, holdRef, seats, status != null ? status : "CONFIRMED");
    }

    /** The envelope's payload arrives as a deserialized map, since its generic type is erased. */
    private Map<?, ?> asMap(Object payload) {
        return payload instanceof Map<?, ?> map ? map : null;
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private List<String> asStringList(Object value) {
        if (!(value instanceof List<?> list)) {
            return null;
        }
        List<String> result = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item != null) {
                result.add(String.valueOf(item));
            }
        }
        return result;
    }
}
