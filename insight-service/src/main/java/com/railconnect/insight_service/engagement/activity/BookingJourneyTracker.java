package com.railconnect.insight_service.engagement.activity;

import com.railconnect.insight_service.engagement.persistence.TrackedBookingEntity;
import com.railconnect.insight_service.engagement.persistence.TrackedBookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

/**
 * Feeds {@code PostJourneyReviewSweepScheduler}'s durable tracking table. A deliberate, minimal
 * addition beyond the documented persisted-entity list (10) - see {@code TrackedBookingEntity}
 * for why it's necessary.
 * <p>
 * <b>Documented assumption:</b> {@code review-service}'s exact {@code ReviewSubmitted} payload
 * shape was not verified in this pass (out of scope to audit that service here); this reads
 * {@code pnr}/{@code bookingReference} and {@code trainNumber} defensively and simply does not
 * clear the pending-review flag if neither is present, rather than guessing incorrectly.
 */
@Component
public class BookingJourneyTracker {

    private static final Logger log = LoggerFactory.getLogger(BookingJourneyTracker.class);

    private final TrackedBookingRepository repository;
    private final Clock clock;

    public BookingJourneyTracker(TrackedBookingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void trackBookingConfirmed(Map<String, Object> payload) {
        String bookingReference = firstNonNull(payload.get("pnr"), payload.get("id"));
        String userId = asString(payload.get("userId"));
        String trainNumber = asString(payload.get("trainNumber"));
        if (bookingReference == null || userId == null || trainNumber == null) {
            log.debug("BookingConfirmed payload missing pnr/userId/trainNumber - skipping journey tracking.");
            return;
        }
        if (repository.existsById(bookingReference)) {
            return;
        }
        LocalDate travelDate = parseDate(payload.get("travelDate"));
        repository.save(new TrackedBookingEntity(bookingReference, userId, trainNumber, travelDate, clock.instant()));
    }

    @Transactional
    public void markReviewed(Map<String, Object> payload) {
        String bookingReference = firstNonNull(payload.get("pnr"), payload.get("bookingReference"), payload.get("bookingId"));
        if (bookingReference == null) {
            log.debug("ReviewSubmitted payload has no recognizable booking reference - cannot clear pending-review flag (documented assumption).");
            return;
        }
        repository.findById(bookingReference).ifPresent(booking -> {
            booking.markReviewed();
            repository.save(booking);
        });
    }

    private static String firstNonNull(Object... values) {
        for (Object value : values) {
            if (value != null) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    private static String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private static LocalDate parseDate(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(String.valueOf(value).substring(0, 10));
        } catch (Exception ex) {
            return null;
        }
    }
}
