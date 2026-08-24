package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Fires on the internal, scheduler-synthesized {@code JourneyCompletedWithoutReview} activity
 * (produced by {@code PostJourneyReviewSweepScheduler} for confirmed bookings whose journey date
 * plus the configured delay has passed with no matching {@code ReviewSubmitted}, 06). Modelled
 * as an ordinary {@link ActivityEvent} flowing through the same evaluate() pipeline as every
 * other trigger, rather than special-cased in the engine, precisely because there is no single
 * incoming platform event this condition can attach to - it is inherently a time-elapsed check.
 */
@Component
public class PostJourneyReviewTrigger implements RecommendationTrigger {

    static final String EVENT_TYPE = "JourneyCompletedWithoutReview";

    @Override
    public boolean matches(ActivityEvent event, UserActivityContext context) {
        return EVENT_TYPE.equals(event.eventType()) && context.userId() != null;
    }

    @Override
    public TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context) {
        return TriggerMatch.of(TriggerType.POST_JOURNEY_REVIEW, priority(), event.eventId(), context.userId(), event.occurredAt(),
                Map.of("trainNumber", String.valueOf(event.entityId())));
    }

    @Override
    public TriggerType type() {
        return TriggerType.POST_JOURNEY_REVIEW;
    }

    @Override
    public Severity priority() {
        return Severity.LOW_URGENCY;
    }
}
