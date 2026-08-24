package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Candidates for a delay-impact trigger (07): always the real delay notice, plus real alternates if a route can be resolved. */
@Component
public class DelayImpactCandidateGenerator implements CandidateGenerator {

    private final CatalogServiceClient catalogServiceClient;
    private final Clock clock;

    public DelayImpactCandidateGenerator(CatalogServiceClient catalogServiceClient, Clock clock) {
        this.catalogServiceClient = catalogServiceClient;
        this.clock = clock;
    }

    @Override
    public boolean supports(TriggerType type) {
        return type == TriggerType.DELAY_IMPACT;
    }

    @Override
    public List<RecommendationCandidate> generate(TriggerMatch match) {
        String trainNumber = String.valueOf(match.context().get("trainNumber"));
        Object delayMinutesObj = match.context().get("delayMinutes");
        int delayMinutes = delayMinutesObj instanceof Number number ? number.intValue() : 0;

        List<RecommendationCandidate> candidates = new ArrayList<>();
        candidates.add(RecommendationCandidate.of("delay_notice", match,
                "Your train is delayed " + delayMinutes + " min",
                "Train " + trainNumber + " is currently running approximately " + delayMinutes + " minutes behind schedule.",
                Map.of("trainNumber", trainNumber, "delayMinutes", delayMinutes),
                clock.instant(), clock.instant().plus(Duration.ofHours(6))));

        Optional<CatalogServiceClient.TrainInfo> train = catalogServiceClient.getTrainByNumber(trainNumber);
        if (train.isPresent()) {
            CatalogServiceClient.TrainInfo t = train.get();
            Optional<List<CatalogServiceClient.TrainSearchResult>> alternates = catalogServiceClient.searchTrains(
                    t.sourceStationCode(), t.destinationStationCode(), clock.instant().toString().substring(0, 10));
            alternates.ifPresent(results -> results.stream()
                    .filter(alt -> !alt.trainNumber().equals(trainNumber))
                    .limit(3)
                    .forEach(alt -> candidates.add(RecommendationCandidate.of("alternate_train", match,
                            "Alternate: " + alt.trainName() + " (" + alt.trainNumber() + ")",
                            "Departs " + alt.departureTime() + ", arrives " + alt.arrivalTime() + ".",
                            Map.of("trainNumber", alt.trainNumber(), "trainName", alt.trainName()),
                            clock.instant(), clock.instant().plus(Duration.ofHours(6))))));
        }

        return candidates;
    }
}
