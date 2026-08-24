package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.feedback.FeedbackType;
import com.railconnect.insight_service.engagement.persistence.FeedbackEventRepository;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import org.springframework.stereotype.Component;

/** Rewards content patterns/channels this specific user has previously clicked (07, 09). */
@Component
public class HistoricalFeedbackRankingStrategy implements RankingStrategy {

    private static final double SATURATION_CLICKS = 5.0;

    private final FeedbackEventRepository feedbackEventRepository;

    public HistoricalFeedbackRankingStrategy(FeedbackEventRepository feedbackEventRepository) {
        this.feedbackEventRepository = feedbackEventRepository;
    }

    @Override
    public double score(RecommendationCandidate candidate, TriggerMatch match) {
        if (match.userId() == null) {
            return 0.5; // neutral prior - no personalization signal available yet
        }
        long pastClicks = feedbackEventRepository.countByUserIdAndCandidateTypeAndType(
                match.userId(), candidate.candidateType(), FeedbackType.CLICK);
        return Math.min(1.0, pastClicks / SATURATION_CLICKS);
    }

    @Override
    public String name() {
        return "historicalFeedback";
    }
}
