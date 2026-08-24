package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;

import java.util.List;

/** One implementation per {@link TriggerType} - real RailConnect data only, never invented (07, 17). */
public interface CandidateGenerator {

    boolean supports(TriggerType type);

    List<RecommendationCandidate> generate(TriggerMatch match);
}
