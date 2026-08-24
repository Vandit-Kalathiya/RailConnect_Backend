package com.railconnect.insight_service.engagement.observability;

import com.railconnect.insight_service.engagement.delivery.DeliveryDecision;
import com.railconnect.insight_service.engagement.recommendation.RankedRecommendation;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The documented funnel/health metrics (12), named consistently with the platform's existing
 * Micrometer/Prometheus conventions (already scraped via {@code /actuator/prometheus}).
 */
@Component
public class EngagementMetrics {

    private final MeterRegistry registry;

    public EngagementMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordTriggerFired(TriggerMatch match) {
        registry.counter("engagement.triggers.fired", "triggerType", match.triggerType().name()).increment();
    }

    public void recordNoCandidateFor(TriggerMatch match) {
        registry.counter("engagement.recommendations.generated", "triggerType", match.triggerType().name(), "outcome", "no_candidate").increment();
    }

    public void recordGenerated(RankedRecommendation rec) {
        registry.counter("engagement.recommendations.generated", "triggerType", rec.trigger().triggerType().name(), "outcome", "scored").increment();
    }

    public void recordDeliveryDecision(RankedRecommendation rec, DeliveryDecision decision) {
        if (decision.approved()) {
            registry.counter("engagement.recommendations.approved", "triggerType", rec.trigger().triggerType().name()).increment();
            registry.counter("engagement.recommendations.delivered", "channel", decision.channel().name()).increment();
        } else {
            registry.counter("engagement.recommendations.suppressed", "reason", decision.suppressionReason().name()).increment();
        }
    }

    public void recordIngestionFailure(String topic) {
        registry.counter("engagement.events.failed", "topic", topic).increment();
    }

    public void recordEventConsumed(String topic) {
        registry.counter("engagement.events.consumed", "topic", topic).increment();
    }

    public void recordFeedback(String type) {
        registry.counter("engagement.feedback." + type.toLowerCase()).increment();
    }

    public Timer.Sample startPipelineTimer() {
        return Timer.start(registry);
    }

    public void stopPipelineTimer(Timer.Sample sample) {
        sample.stop(registry.timer("engagement.pipeline.duration"));
    }

    public void recordIngestionLag(Duration lag) {
        registry.timer("engagement.ingestion.lag").record(lag);
    }
}
