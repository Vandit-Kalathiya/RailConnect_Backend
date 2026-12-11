package com.railconnect.booking_service.event;

import com.railconnect.booking_service.repository.BookingRepository;
import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Consumes {@code UserDeleted} events from {@code user.events} to delete
 * user bookings (cascading to booking passengers via database foreign keys).
 */
@Component("bookingUserEventConsumer")
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    private final BookingRepository bookingRepository;

    public UserEventConsumer(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = "booking-user-group")
    @Transactional
    public void onUserEvent(EventEnvelope<?> envelope) {
        if (envelope == null || !"UserDeleted".equalsIgnoreCase(envelope.getEventType())) {
            return;
        }
        Object rawPayload = envelope.getPayload();
        if (!(rawPayload instanceof Map<?, ?> payload)) {
            return;
        }
        Object rawUserId = payload.get("userId");
        String userId = rawUserId != null ? rawUserId.toString() : null;
        if (userId == null || userId.isBlank()) {
            return;
        }

        int deletedBookings = bookingRepository.deleteAllByUserId(userId);
        log.info("Cleaned up user data in booking-service for userId={}: bookings={}", userId, deletedBookings);
    }
}
