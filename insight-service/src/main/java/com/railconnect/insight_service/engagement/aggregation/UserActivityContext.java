package com.railconnect.insight_service.engagement.aggregation;

import java.util.Set;

/**
 * Read projection over a user's short-term behaviour (05) - regenerable from Redis at any time,
 * never itself persisted (10). Handed to every {@link com.railconnect.insight_service.engagement.trigger.RecommendationTrigger}'s
 * {@code matches()} call.
 *
 * @param recentActivitySummaries compact {@code ActivityEvent.summarize()} strings from the last rolling window
 * @param activeBookings train identifiers (train number - see {@code ActivityAggregator} join-key note) the user currently holds a confirmed booking on
 */
public record UserActivityContext(String userId, Set<String> recentActivitySummaries, Set<String> activeBookings) {

    public static UserActivityContext empty(String userId) {
        return new UserActivityContext(userId, Set.of(), Set.of());
    }
}
