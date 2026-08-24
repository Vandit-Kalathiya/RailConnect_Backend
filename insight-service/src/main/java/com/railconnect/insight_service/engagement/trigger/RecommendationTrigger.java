package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;

/**
 * The extensibility contract (06): a self-contained, independently testable rule. Adding a new
 * trigger means implementing this interface and registering the bean - nothing in
 * {@link RecommendationTriggerEngine} changes.
 * <p>
 * {@link #matches} and {@link #buildMatch} MUST be pure functions of the given event/context -
 * no network calls, no DB writes, no randomness, no side effects. All side effects (candidate
 * generation touching real train/catalog data, delivery) happen strictly downstream.
 */
public interface RecommendationTrigger {

    boolean matches(ActivityEvent event, UserActivityContext context);

    TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context);

    TriggerType type();

    Severity priority();
}
