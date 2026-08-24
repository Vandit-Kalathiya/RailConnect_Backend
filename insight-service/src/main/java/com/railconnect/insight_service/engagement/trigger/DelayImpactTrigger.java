package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * The flagship vertical slice (06 §Delay Impact). Fires when a train the user has an active
 * booking on is delayed beyond the configured threshold.
 */
@Component
public class DelayImpactTrigger implements RecommendationTrigger {

    private final EngagementProperties properties;

    public DelayImpactTrigger(EngagementProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean matches(ActivityEvent event, UserActivityContext context) {
        if (!"TrainDelayed".equals(event.eventType())) {
            return false;
        }
        Integer delayMinutes = event.payloadInt("delayMinutes");
        String trainNumber = event.entityId();
        return delayMinutes != null && delayMinutes >= properties.getTriggers().getDelayThresholdMinutes()
                && trainNumber != null && context.activeBookings().contains(trainNumber);
    }

    @Override
    public TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context) {
        return TriggerMatch.of(TriggerType.DELAY_IMPACT, priority(), event.eventId(), context.userId(), event.occurredAt(),
                Map.of("trainNumber", event.entityId(), "delayMinutes", event.payloadInt("delayMinutes")));
    }

    @Override
    public TriggerType type() {
        return TriggerType.DELAY_IMPACT;
    }

    @Override
    public Severity priority() {
        return Severity.TIME_SENSITIVE;
    }
}
