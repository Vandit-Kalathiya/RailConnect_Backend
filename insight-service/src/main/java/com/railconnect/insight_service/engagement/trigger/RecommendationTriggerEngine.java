package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.ActivityAggregator;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The trigger registry (06): Spring auto-wires every {@link RecommendationTrigger} bean - no
 * registry edits needed to add a new one. A single misbehaving trigger is isolated so it cannot
 * prevent evaluation of the others (14).
 * <p>
 * <b>Fan-out extension:</b> the documented pseudocode evaluates triggers against a single
 * {@code contextFor(event.userId())} - correct for user-scoped events (booking, seat-hold), but
 * a delay event has no {@code userId} of its own (it can affect many users at once). For such
 * events this engine fans out across every user the {@link ActivityAggregator}'s reverse index
 * says is affected, evaluating each trigger once per affected user - the only way the delay
 * scenario (06's flagship vertical slice) can actually produce a match for the right users.
 */
@Component
public class RecommendationTriggerEngine {

    private static final Logger log = LoggerFactory.getLogger(RecommendationTriggerEngine.class);

    private final List<RecommendationTrigger> registeredTriggers;
    private final ActivityAggregator aggregator;
    private final EngagementProperties properties;

    public RecommendationTriggerEngine(List<RecommendationTrigger> registeredTriggers,
                                        ActivityAggregator aggregator,
                                        EngagementProperties properties) {
        this.registeredTriggers = registeredTriggers;
        this.aggregator = aggregator;
        this.properties = properties;
    }

    public List<TriggerMatch> evaluate(ActivityEvent event) {
        List<TriggerMatch> matches = new ArrayList<>();
        for (String userId : affectedUsers(event)) {
            UserActivityContext context = aggregator.contextFor(userId);
            for (RecommendationTrigger trigger : registeredTriggers) {
                if (!properties.isTriggerEnabled(trigger.type().name())) {
                    continue;
                }
                try {
                    if (trigger.matches(event, context)) {
                        matches.add(trigger.buildMatch(event, context));
                    }
                } catch (Exception ex) {
                    log.error("Trigger evaluation failed for '{}' on event '{}' - isolated, continuing with remaining triggers: {}",
                            trigger.type(), event.eventId(), ex.getMessage(), ex);
                }
            }
        }
        return matches;
    }

    private Set<String> affectedUsers(ActivityEvent event) {
        if (event.userId() != null) {
            return Set.of(event.userId());
        }
        if ("Train".equals(event.entityType())) {
            return aggregator.usersBookedOnTrain(event.entityId());
        }
        return Set.of();
    }
}
