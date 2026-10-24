package com.railconnect.user_service.event;

import com.railconnect.common.event.EventEnvelope;
import com.railconnect.user_service.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Consumes {@code booking.events} to keep the per-user booking counter current.
 *
 * <p>Messages are published as {@link EventEnvelope}, which is the type the consumer factory is
 * configured to deserialize into. Declaring the parameter as {@code Map} instead caused every
 * message to fail conversion and be dropped before this method ever ran.
 */
@Component
public class UserBookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserBookingEventConsumer.class);

    private final UserRepository userRepository;

    public UserBookingEventConsumer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @KafkaListener(topics = "booking.events", groupId = "user-service-booking-group")
    @Transactional
    public void handleBookingEvents(EventEnvelope<?> event) {
        if (event == null) {
            return;
        }

        String eventType = event.getEventType();
        if (!"BookingConfirmed".equalsIgnoreCase(eventType)
                && !"BookingCompleted".equalsIgnoreCase(eventType)) {
            return;
        }

        String userId = extractUserId(event.getPayload());
        if (userId == null || userId.isBlank()) {
            log.debug("Booking event {} carried no userId; nothing to update", eventType);
            return;
        }

        userRepository.findById(userId).ifPresentOrElse(user -> {
            int updated = user.getTotalBookings() + 1;
            user.setTotalBookings(updated);
            userRepository.save(user);
            log.info("Incremented booking count for user {} to {}", userId, updated);
        }, () -> log.warn("Booking event referenced unknown user {}", userId));
    }

    /**
     * Reads {@code payload.userId}.
     *
     * <p>The payload arrives as a deserialized map (the envelope's generic type is erased on the
     * wire), so it is read defensively rather than cast.
     */
    private String extractUserId(Object payload) {
        if (payload instanceof Map<?, ?> map) {
            Object userId = map.get("userId");
            return userId != null ? String.valueOf(userId) : null;
        }
        return null;
    }
}
