package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;

import java.util.Map;
import java.util.Optional;

/**
 * The winning, scored candidate for a fired trigger (07) - or {@link #none} if no candidate was
 * good/available, which is itself a valid, logged outcome (a fired trigger doesn't always have
 * something worth recommending).
 */
public record RankedRecommendation(TriggerMatch trigger, RecommendationCandidate candidate, double score,
                                    Map<String, Double> scoreBreakdown) {

    public static RankedRecommendation none(TriggerMatch trigger) {
        return new RankedRecommendation(trigger, null, 0.0, Map.of());
    }

    public boolean isEmpty() {
        return candidate == null;
    }

    public Optional<RecommendationCandidate> candidateOptional() {
        return Optional.ofNullable(candidate);
    }
}
