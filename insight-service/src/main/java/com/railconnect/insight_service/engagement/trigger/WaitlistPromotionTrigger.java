package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/** Inherently time-critical for the affected passenger - fires unconditionally (06). */
@Component
public class WaitlistPromotionTrigger implements RecommendationTrigger {

    private static final Set<String> PROMOTION_EVENT_TYPES = Set.of("RACPromoted", "WaitlistPromoted");

    @Override
    public boolean matches(ActivityEvent event, UserActivityContext context) {
        return PROMOTION_EVENT_TYPES.contains(event.eventType()) && context.userId() != null;
    }

    @Override
    public TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context) {
        return TriggerMatch.of(TriggerType.WAITLIST_PROMOTION, priority(), event.eventId(), context.userId(), event.occurredAt(),
                Map.of("eventType", event.eventType(), "entityId", String.valueOf(event.entityId())));
    }

    @Override
    public TriggerType type() {
        return TriggerType.WAITLIST_PROMOTION;
    }

    @Override
    public Severity priority() {
        return Severity.TIME_SENSITIVE;
    }
}
