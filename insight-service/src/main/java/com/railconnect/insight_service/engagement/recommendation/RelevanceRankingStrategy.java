package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Rewards a specific, actionable candidate (a real alternate train) over a purely informational fallback (07). */
@Component
public class RelevanceRankingStrategy implements RankingStrategy {

    private static final Set<String> ACTIONABLE_TYPES = Set.of("alternate_train", "rebook_alternate");

    @Override
    public double score(RecommendationCandidate candidate, TriggerMatch match) {
        return ACTIONABLE_TYPES.contains(candidate.candidateType()) ? 1.0 : 0.6;
    }

    @Override
    public String name() {
        return "relevance";
    }
}
