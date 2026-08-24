package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.engagement.persistence.RecommendationEntity;
import com.railconnect.insight_service.engagement.persistence.RecommendationRepository;
import com.railconnect.insight_service.engagement.persistence.TriggerFiringEntity;
import com.railconnect.insight_service.engagement.recommendation.RankedRecommendation;
import com.railconnect.insight_service.event.InsightEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

/**
 * Persists every ranked recommendation with its {@link DeliveryDecision} (10, 47). Actual
 * delivery is always delegated to the existing Notification Service (08, 31) - this module
 * publishes an {@link InsightEventPayload} on the platform's existing {@code insight.events}
 * topic exactly like every other insight-service feature already does; Notification Service's
 * {@code NotificationKafkaConsumer.handleInsightEvents} already routes it to a private WebSocket
 * queue (when {@code userId} is set) or a public broadcast topic (when it isn't), and owns
 * retry/DLQ for that delivery. insight-service never runs its own WebSocket server or a second
 * delivery pipeline (05 of the "no duplicate service ownership" instructions).
 * <p>
 * The selected {@link Channel} is still recorded (score/preference-driven, for observability and
 * future extensibility) even though every channel is delivered via the same
 * {@code insight.events} publication today - email/push/SMS-specific notification-service
 * contracts beyond WebSocket push were not available/verified to wire up in this pass.
 */
@Component
public class RecommendationDeliveryService {

    private final RecommendationRepository recommendationRepository;
    private final InsightEventPublisher eventPublisher;
    private final Clock clock;

    public RecommendationDeliveryService(RecommendationRepository recommendationRepository,
                                          InsightEventPublisher eventPublisher, Clock clock) {
        this.recommendationRepository = recommendationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public RecommendationEntity persistAndDeliver(TriggerFiringEntity firing, RankedRecommendation ranked, DeliveryDecision decision) {
        RecommendationEntity entity = new RecommendationEntity(
                firing.getId(), ranked.trigger().userId(), ranked.candidate().candidateType(),
                ranked.candidate().title(), ranked.candidate().body(), ranked.score(), ranked.scoreBreakdown(),
                ranked.trigger().triggerType(), clock.instant());

        if (decision.approved()) {
            entity.approve(decision.channel());
        } else {
            entity.suppress(decision.suppressionReason());
        }
        entity = recommendationRepository.save(entity);

        if (decision.approved()) {
            deliver(entity);
        }
        return entity;
    }

    private void deliver(RecommendationEntity rec) {
        InsightEventPayload payload = new InsightEventPayload(
                UUID.randomUUID().toString(), rec.getUserId(), rec.getCategory().name(), rec.getTitle(), rec.getBody(),
                rec.getCategory().name(), Map.of("recommendationId", rec.getId(), "candidateType", rec.getCandidateType()),
                severityFor(rec));
        eventPublisher.publishTransitInsight(rec.getUserId() != null ? rec.getUserId() : "BROADCAST", payload);
    }

    private static String severityFor(RecommendationEntity rec) {
        return switch (rec.getCategory()) {
            case DELAY_IMPACT, WAITLIST_PROMOTION -> "WARNING";
            case ABANDONED_SEAT_HOLD, POST_CANCELLATION_REBOOK, POST_JOURNEY_REVIEW -> "INFO";
        };
    }
}
