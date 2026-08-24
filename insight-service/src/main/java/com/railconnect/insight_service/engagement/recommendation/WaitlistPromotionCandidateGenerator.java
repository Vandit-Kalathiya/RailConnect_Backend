package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class WaitlistPromotionCandidateGenerator implements CandidateGenerator {

    private final Clock clock;

    public WaitlistPromotionCandidateGenerator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean supports(TriggerType type) {
        return type == TriggerType.WAITLIST_PROMOTION;
    }

    @Override
    public List<RecommendationCandidate> generate(TriggerMatch match) {
        String eventType = String.valueOf(match.context().get("eventType"));
        boolean racPromotion = "RACPromoted".equals(eventType);
        return List.of(RecommendationCandidate.of("waitlist_promotion", match,
                racPromotion ? "You've moved to RAC!" : "You're confirmed!",
                racPromotion
                        ? "Your waitlisted booking has been promoted to RAC - you now have a partial berth."
                        : "Your waitlisted/RAC booking has been promoted to a confirmed seat.",
                Map.of("eventType", eventType),
                clock.instant(), clock.instant().plus(Duration.ofHours(12))));
    }
}
