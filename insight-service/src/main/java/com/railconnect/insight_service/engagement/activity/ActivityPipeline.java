package com.railconnect.insight_service.engagement.activity;

import com.railconnect.insight_service.engagement.aggregation.ActivityAggregator;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.delivery.DeliveryDecision;
import com.railconnect.insight_service.engagement.delivery.DeliveryGate;
import com.railconnect.insight_service.engagement.delivery.RecommendationDeliveryService;
import com.railconnect.insight_service.engagement.observability.EngagementMetrics;
import com.railconnect.insight_service.engagement.persistence.TriggerFiringEntity;
import com.railconnect.insight_service.engagement.persistence.TriggerFiringRepository;
import com.railconnect.insight_service.engagement.recommendation.RankedRecommendation;
import com.railconnect.insight_service.engagement.recommendation.RecommendationEngine;
import com.railconnect.insight_service.engagement.trigger.RecommendationTriggerEngine;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * The full signal-to-delivery orchestration for a single canonical {@link ActivityEvent} (03,
 * 15 §{@code ActivityEventListener}), factored out of the Kafka listener itself so the exact
 * same pipeline can also be driven by {@code PostJourneyReviewSweepScheduler}'s
 * synthesized events - one processing path, two entry points.
 * <p>
 * Golden architectural rule (107) preserved: signal processing (aggregation) -&gt; opportunity
 * detection (triggers) -&gt; decisioning (ranking) -&gt; policy enforcement (frequency cap/preferences)
 * -&gt; delivery -&gt; (learning happens asynchronously via {@code FeedbackTracker}, fed by the API).
 */
@Component
public class ActivityPipeline {

    private static final Logger log = LoggerFactory.getLogger(ActivityPipeline.class);

    private final ActivityAggregator aggregator;
    private final RecommendationTriggerEngine triggerEngine;
    private final RecommendationEngine recommendationEngine;
    private final DeliveryGate deliveryGate;
    private final RecommendationDeliveryService deliveryService;
    private final TriggerFiringRepository triggerFiringRepository;
    private final EngagementMetrics metrics;
    private final EngagementProperties properties;
    private final Clock clock;

    public ActivityPipeline(ActivityAggregator aggregator, RecommendationTriggerEngine triggerEngine,
                             RecommendationEngine recommendationEngine, DeliveryGate deliveryGate,
                             RecommendationDeliveryService deliveryService, TriggerFiringRepository triggerFiringRepository,
                             EngagementMetrics metrics, EngagementProperties properties, Clock clock) {
        this.aggregator = aggregator;
        this.triggerEngine = triggerEngine;
        this.recommendationEngine = recommendationEngine;
        this.deliveryGate = deliveryGate;
        this.deliveryService = deliveryService;
        this.triggerFiringRepository = triggerFiringRepository;
        this.metrics = metrics;
        this.properties = properties;
        this.clock = clock;
    }

    public void process(ActivityEvent event) {
        if (!properties.isTrackingEnabled()) {
            return;
        }
        Timer.Sample sample = metrics.startPipelineTimer();
        try {
            metrics.recordIngestionLag(java.time.Duration.between(event.occurredAt(), clock.instant()));
            aggregator.onActivityEvent(event);

            List<TriggerMatch> matches = triggerEngine.evaluate(event);
            for (TriggerMatch match : matches) {
                processMatch(match, event.correlationId());
            }
        } finally {
            metrics.stopPipelineTimer(sample);
        }
    }

    private void processMatch(TriggerMatch match, String correlationId) {
        metrics.recordTriggerFired(match);
        TriggerFiringEntity firing = triggerFiringRepository.save(TriggerFiringEntity.from(match, correlationId));

        try {
            RankedRecommendation ranked = recommendationEngine.generate(match);
            if (ranked.isEmpty()) {
                metrics.recordNoCandidateFor(match);
                return;
            }
            metrics.recordGenerated(ranked);

            DeliveryDecision decision = deliveryGate.evaluate(ranked);
            deliveryService.persistAndDeliver(firing, ranked, decision);
            metrics.recordDeliveryDecision(ranked, decision);
        } catch (Exception ex) {
            log.error("Recommendation generation/delivery failed for trigger '{}' (triggerFiringId={}) - isolated per trigger match (14): {}",
                    match.triggerType(), firing.getId(), ex.getMessage(), ex);
        }
    }
}
