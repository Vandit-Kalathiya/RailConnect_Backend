package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class PostJourneyReviewCandidateGenerator implements CandidateGenerator {

    private final Clock clock;

    public PostJourneyReviewCandidateGenerator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean supports(TriggerType type) {
        return type == TriggerType.POST_JOURNEY_REVIEW;
    }

    @Override
    public List<RecommendationCandidate> generate(TriggerMatch match) {
        String trainNumber = String.valueOf(match.context().get("trainNumber"));
        return List.of(RecommendationCandidate.of("post_journey_review_prompt", match,
                "How was your journey?",
                "You recently travelled on train " + trainNumber + " - leave a quick review to help other passengers.",
                Map.of("trainNumber", trainNumber),
                clock.instant(), clock.instant().plus(Duration.ofDays(7))));
    }
}
