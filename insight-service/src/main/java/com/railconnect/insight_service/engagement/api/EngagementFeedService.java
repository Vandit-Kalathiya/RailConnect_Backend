package com.railconnect.insight_service.engagement.api;

import com.railconnect.common.exception.ForbiddenException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.insight_service.engagement.feedback.FeedbackTracker;
import com.railconnect.insight_service.engagement.persistence.RecommendationEntity;
import com.railconnect.insight_service.engagement.persistence.RecommendationRepository;
import com.railconnect.insight_service.engagement.persistence.TriggerFiringEntity;
import com.railconnect.insight_service.engagement.persistence.TriggerFiringRepository;
import com.railconnect.insight_service.engagement.recommendation.RecommendationStatus;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



/**
 * The application service behind the documented REST surface (11) - ownership-checked reads and
 * feedback recording. Never exposes the JPA entities directly to the controller (44).
 */
@Service
public class EngagementFeedService {

    private final RecommendationRepository recommendationRepository;
    private final TriggerFiringRepository triggerFiringRepository;
    private final FeedbackTracker feedbackTracker;

    public EngagementFeedService(RecommendationRepository recommendationRepository,
                                  TriggerFiringRepository triggerFiringRepository,
                                  FeedbackTracker feedbackTracker) {
        this.recommendationRepository = recommendationRepository;
        this.triggerFiringRepository = triggerFiringRepository;
        this.feedbackTracker = feedbackTracker;
    }

    @Transactional(readOnly = true)
    public Page<RecommendationCardDto> feedFor(String userId, int page, int size) {
        return recommendationRepository
                .findByUserIdAndStatusOrderByCreatedAtDesc(userId, RecommendationStatus.APPROVED, PageRequest.of(page, size))
                .map(entity -> RecommendationCardDto.from(entity, reasonFor(entity)));
    }

    /** Ownership-checked: only records feedback for a recommendation actually belonging to {@code userId}. */
    @Transactional
    public void recordImpression(String recommendationId, String userId) {
        withOwnedRecommendation(recommendationId, userId, id -> feedbackTracker.recordImpression(id));
    }

    @Transactional
    public void recordClick(String recommendationId, String userId) {
        withOwnedRecommendation(recommendationId, userId, id -> feedbackTracker.recordClick(id));
    }

    @Transactional
    public void recordDismissal(String recommendationId, String userId) {
        withOwnedRecommendation(recommendationId, userId, id -> feedbackTracker.recordDismissal(id));
    }

    @Transactional(readOnly = true)
    public RecommendationExplanationDto explanationFor(String recommendationId, String userId) {
        RecommendationEntity rec = ownedRecommendation(recommendationId, userId);
        TriggerFiringEntity firing = triggerFiringRepository.findById(rec.getTriggerFiringId())
                .orElseThrow(() -> new ResourceNotFoundException("Trigger firing not found for recommendation " + recommendationId));
        return new RecommendationExplanationDto(rec.getId(), rec.getCategory().name(), reasonFor(rec),
                rec.getScore(), rec.getScoreBreakdown(), firing.getMatchContext());
    }

    private void withOwnedRecommendation(String recommendationId, String userId, java.util.function.Consumer<String> action) {
        ownedRecommendation(recommendationId, userId);
        action.accept(recommendationId);
    }

    private RecommendationEntity ownedRecommendation(String recommendationId, String userId) {
        RecommendationEntity rec = recommendationRepository.findById(recommendationId)
                .orElseThrow(() -> new ResourceNotFoundException("Recommendation not found: " + recommendationId));
        if (rec.getUserId() != null && !rec.getUserId().equals(userId)) {
            throw new ForbiddenException("User does not own this recommendation");
        }
        return rec;
    }

    private String reasonFor(RecommendationEntity rec) {
        TriggerType category = rec.getCategory();
        return switch (category) {
            case DELAY_IMPACT -> "Because a train you're booked on is currently delayed.";
            case WAITLIST_PROMOTION -> "Because your waitlisted/RAC booking status just changed.";
            case ABANDONED_SEAT_HOLD -> "Because a seat hold you started recently expired before payment.";
            case POST_CANCELLATION_REBOOK -> "Because you recently cancelled a booking and similar trains are available.";
            case POST_JOURNEY_REVIEW -> "Because your journey has completed and you haven't left a review yet.";
        };
    }
}
