package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;

/**
 * One pluggable, deterministic scoring signal (07). Must return a value in {@code [0.0, 1.0]}
 * so weighted combination (see {@code RecommendationEngine}) stays meaningful regardless of how
 * many strategies are registered.
 */
public interface RankingStrategy {

    double score(RecommendationCandidate candidate, TriggerMatch match);

    /** Matches the key used in {@code engagement.ranking.weights.<name>} configuration. */
    String name();
}
