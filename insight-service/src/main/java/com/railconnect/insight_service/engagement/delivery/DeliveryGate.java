package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.persistence.RecommendationRepository;
import com.railconnect.insight_service.engagement.recommendation.RankedRecommendation;
import com.railconnect.insight_service.engagement.recommendation.RecommendationStatus;
import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

/**
 * The delivery decision pipeline (08): preference check, duplicate suppression, then the
 * distributed-safe frequency cap - in that order, exactly as documented. A trigger engine that
 * doesn't cap itself becomes spam; this is the stage that prevents that.
 */
@Component
public class DeliveryGate {

    private static final Logger log = LoggerFactory.getLogger(DeliveryGate.class);

    private final UserServiceClient userServiceClient;
    private final FrequencyCapStore frequencyCapStore;
    private final RecommendationRepository recommendationRepository;
    private final EngagementProperties properties;
    private final Clock clock;

    public DeliveryGate(UserServiceClient userServiceClient, FrequencyCapStore frequencyCapStore,
                         RecommendationRepository recommendationRepository, EngagementProperties properties, Clock clock) {
        this.userServiceClient = userServiceClient;
        this.frequencyCapStore = frequencyCapStore;
        this.recommendationRepository = recommendationRepository;
        this.properties = properties;
        this.clock = clock;
    }

    public DeliveryDecision evaluate(RankedRecommendation rec) {
        if (!properties.isDeliveryEnabled()) {
            return DeliveryDecision.suppressed(SuppressionReason.INVALID_CONTEXT);
        }
        TriggerType category = rec.trigger().triggerType();
        Severity severity = rec.trigger().severity();
        String userId = rec.trigger().userId();

        NotificationPreferences prefs = resolvePreferences(userId, severity);
        if (prefs == null) {
            log.info("Suppressing recommendation for user '{}' - User Service unavailable and no cached preferences (14, 46)", userId);
            return DeliveryDecision.suppressed(SuppressionReason.USER_SERVICE_UNAVAILABLE);
        }
        if (!prefs.allows(category)) {
            return DeliveryDecision.suppressed(SuppressionReason.OPTED_OUT);
        }

        if (isDuplicate(userId, category, rec.candidate().candidateType())) {
            return DeliveryDecision.suppressed(SuppressionReason.DUPLICATE);
        }

        if (frequencyCapStore.incrementAndCheckExceedsCap(userId, category, severity)) {
            return DeliveryDecision.suppressed(SuppressionReason.FREQUENCY_CAPPED);
        }

        return DeliveryDecision.approved(bestChannelFor(prefs));
    }

    /** Fails closed except the documented TIME_SENSITIVE exemption using cached preferences (14, 46). */
    private NotificationPreferences resolvePreferences(String userId, Severity severity) {
        Optional<NotificationPreferences> live = userServiceClient.preferencesFor(userId);
        if (live.isPresent()) {
            return live.get();
        }
        if (severity == Severity.TIME_SENSITIVE) {
            return userServiceClient.cachedPreferencesFor(userId).orElseGet(NotificationPreferences::allowAllDefault);
        }
        return null; // fail closed for STANDARD/LOW_URGENCY
    }

    private boolean isDuplicate(String userId, TriggerType category, String candidateType) {
        return recommendationRepository.existsByUserIdAndCategoryAndCandidateTypeAndStatusAndCreatedAtAfter(
                userId, category, candidateType, RecommendationStatus.APPROVED,
                clock.instant().minus(properties.getDelivery().getDedupWindow()));
    }

    private Channel bestChannelFor(NotificationPreferences prefs) {
        if (prefs.preferredChannel() == Channel.EMAIL && prefs.emailEnabled()) {
            return Channel.EMAIL;
        }
        if (prefs.preferredChannel() == Channel.PUSH && prefs.pushEnabled()) {
            return Channel.PUSH;
        }
        if (prefs.preferredChannel() == Channel.SMS && prefs.smsEnabled()) {
            return Channel.SMS;
        }
        return Channel.IN_APP;
    }
}
