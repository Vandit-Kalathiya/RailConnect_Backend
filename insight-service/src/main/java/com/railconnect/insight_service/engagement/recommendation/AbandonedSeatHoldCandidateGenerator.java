package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class AbandonedSeatHoldCandidateGenerator implements CandidateGenerator {

    private final Clock clock;

    public AbandonedSeatHoldCandidateGenerator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean supports(TriggerType type) {
        return type == TriggerType.ABANDONED_SEAT_HOLD;
    }

    @Override
    public List<RecommendationCandidate> generate(TriggerMatch match) {
        return List.of(RecommendationCandidate.of("abandoned_hold_reengagement", match,
                "Still interested in that journey?",
                "Your seat hold expired before payment completed. Search availability again to rebook.",
                Map.of("holdReference", String.valueOf(match.context().get("holdReference"))),
                clock.instant(), clock.instant().plus(Duration.ofHours(24))));
    }
}
