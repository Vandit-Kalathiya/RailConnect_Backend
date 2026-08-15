package com.railconnect.user_service.event;

import com.railconnect.user_service.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Component
public class UserBookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserBookingEventConsumer.class);

    private final UserRepository userRepository;

    public UserBookingEventConsumer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @KafkaListener(topics = "booking.events", groupId = "user-service-booking-group")
    @Transactional
    public void handleBookingEvents(Map<String, Object> event) {
        String eventType = (String) event.get("eventType");
        if ("BookingConfirmed".equalsIgnoreCase(eventType) || "BookingCompleted".equalsIgnoreCase(eventType)) {
            Map<?, ?> payload = (Map<?, ?>) event.get("payload");
            if (payload != null && payload.get("userId") != null) {
                String userId = payload.get("userId").toString();
                userRepository.findById(userId).ifPresent(user -> {
                    user.setTotalBookings(user.getTotalBookings() + 1);
                    userRepository.save(user);
                    log.info("Incremented booking count for user: {}", userId);
                });
            }
        }
    }
}
