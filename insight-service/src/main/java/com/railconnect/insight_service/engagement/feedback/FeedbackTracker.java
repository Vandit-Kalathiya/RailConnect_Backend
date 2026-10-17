package com.railconnect.insight_service.engagement.feedback;

import com.railconnect.insight_service.engagement.persistence.FeedbackEventEntity;
import com.railconnect.insight_service.engagement.persistence.FeedbackEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Tracks impression/click/conversion/dismissal feedback (09), each tied back to the originating
 * recommendation. Feedback is deliberately write-only-per-call but NOT write-only-overall: it is
 * read back by {@code HistoricalFeedbackRankingStrategy} (07) to influence future ranking - the
 * whole point of a closed feedback loop (34).
 * <p>
 * Duplicate feedback of the same type for the same recommendation is rejected at the database
 * level (unique constraint on {@code (recommendation_id, type)}) rather than a racy
 * check-then-insert, so concurrent duplicate submissions are still handled correctly (35, 37).
 */
@Component
public class FeedbackTracker {

    private static final Logger log = LoggerFactory.getLogger(FeedbackTracker.class);

    private final FeedbackEventRepository repository;
    private final Clock clock;

    public FeedbackTracker(FeedbackEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void recordImpression(String recommendationId) {
        record(recommendationId, FeedbackType.IMPRESSION, null);
    }

    @Transactional
    public void recordClick(String recommendationId) {
        record(recommendationId, FeedbackType.CLICK, null);
    }

    @Transactional
    public void recordDismissal(String recommendationId) {
        record(recommendationId, FeedbackType.DISMISSAL, null);
    }

    @Transactional
    public void recordConversion(String recommendationId, String conversionType) {
        record(recommendationId, FeedbackType.CONVERSION, conversionType);
    }

    private void record(String recommendationId, FeedbackType type, String conversionType) {
        if (repository.findByRecommendationIdAndType(recommendationId, type).isPresent()) {
            log.debug("Duplicate {} feedback for recommendation '{}' ignored (already present)", type, recommendationId);
            return;
        }
        try {
            repository.saveAndFlush(new FeedbackEventEntity(recommendationId, type, conversionType, clock.instant()));
        } catch (DataIntegrityViolationException ex) {
            log.debug("Duplicate {} feedback for recommendation '{}' ignored (idempotent, 35/87)", type, recommendationId);
        }
    }
}
