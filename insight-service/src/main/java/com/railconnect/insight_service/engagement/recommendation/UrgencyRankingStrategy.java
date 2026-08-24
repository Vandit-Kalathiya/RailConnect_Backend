package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import org.springframework.stereotype.Component;

/** Time-sensitive triggers rank actionable options above informational ones (07). */
@Component
public class UrgencyRankingStrategy implements RankingStrategy {

    @Override
    public double score(RecommendationCandidate candidate, TriggerMatch match) {
        return switch (match.severity()) {
            case TIME_SENSITIVE -> 1.0;
            case STANDARD -> 0.5;
            case LOW_URGENCY -> 0.2;
        };
    }

    @Override
    public String name() {
        return "urgency";
    }
}
