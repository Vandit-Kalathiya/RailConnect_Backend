package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Only produces a candidate when real alternate trains genuinely exist for the same route (07, 17). */
@Component
public class PostCancellationRebookCandidateGenerator implements CandidateGenerator {

    private final CatalogServiceClient catalogServiceClient;
    private final Clock clock;

    public PostCancellationRebookCandidateGenerator(CatalogServiceClient catalogServiceClient, Clock clock) {
        this.catalogServiceClient = catalogServiceClient;
        this.clock = clock;
    }

    @Override
    public boolean supports(TriggerType type) {
        return type == TriggerType.POST_CANCELLATION_REBOOK;
    }

    @Override
    public List<RecommendationCandidate> generate(TriggerMatch match) {
        String trainNumber = String.valueOf(match.context().get("trainNumber"));
        return catalogServiceClient.getTrainByNumber(trainNumber)
                .flatMap(train -> catalogServiceClient.searchTrains(train.sourceStationCode(), train.destinationStationCode(),
                        clock.instant().toString().substring(0, 10)))
                .map(alternates -> alternates.stream()
                        .filter(alt -> !alt.trainNumber().equals(trainNumber))
                        .limit(3)
                        .map(alt -> RecommendationCandidate.of("rebook_alternate", match,
                                "Still available: " + alt.trainName(),
                                "Train " + alt.trainNumber() + " runs the same route and still has availability.",
                                Map.of("trainNumber", alt.trainNumber()),
                                clock.instant(), clock.instant().plus(Duration.ofDays(2))))
                        .toList())
                .orElse(List.of()); // no real alternates found - a valid, honest "no candidate" outcome (07)
    }
}
