package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.activity.ActivityPipeline;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.persistence.TrackedBookingEntity;
import com.railconnect.insight_service.engagement.persistence.TrackedBookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Synthesizes the internal {@code JourneyCompletedWithoutReview} activity for
 * {@link PostJourneyReviewTrigger} - see that class and {@code TrackedBookingEntity} for why
 * this condition cannot attach to any single incoming platform event and needs a time-elapsed
 * sweep instead (06, 15 phase 9).
 */
@Component
public class PostJourneyReviewSweepScheduler {

    private static final Logger log = LoggerFactory.getLogger(PostJourneyReviewSweepScheduler.class);

    private final TrackedBookingRepository repository;
    private final ActivityPipeline pipeline;
    private final EngagementProperties properties;
    private final Clock clock;

    public PostJourneyReviewSweepScheduler(TrackedBookingRepository repository, ActivityPipeline pipeline,
                                            EngagementProperties properties, Clock clock) {
        this.repository = repository;
        this.pipeline = pipeline;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    @Transactional
    public void sweep() {
        if (!properties.isTrackingEnabled()) {
            return;
        }
        LocalDate cutoff = LocalDate.ofInstant(
                clock.instant().minus(properties.getTriggers().getPostJourneyReviewDelay()), clock.getZone());

        List<TrackedBookingEntity> pending = repository.findByReviewedFalseAndReviewNudgeSentFalseAndTravelDateLessThanEqual(cutoff);
        for (TrackedBookingEntity booking : pending) {
            try {
                pipeline.process(new ActivityEvent(
                        UUID.randomUUID().toString(), PostJourneyReviewTrigger.EVENT_TYPE, "1.0", clock.instant(),
                        null, booking.getUserId(), null, "Booking", booking.getTrainNumber(),
                        "insight-service-scheduler", Map.of("trainNumber", booking.getTrainNumber())));
                booking.markReviewNudgeSent();
                repository.save(booking);
            } catch (Exception ex) {
                log.error("Post-journey review sweep failed for booking '{}': {}", booking.getBookingReference(), ex.getMessage(), ex);
            }
        }
    }
}
