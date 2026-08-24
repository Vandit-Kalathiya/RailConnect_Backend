package com.railconnect.insight_service.engagement.persistence;

import com.railconnect.insight_service.engagement.recommendation.RecommendationStatus;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface RecommendationRepository extends JpaRepository<RecommendationEntity, String> {

    Page<RecommendationEntity> findByUserIdAndStatusOrderByCreatedAtDesc(String userId, RecommendationStatus status, Pageable pageable);

    boolean existsByUserIdAndCategoryAndCandidateTypeAndStatusAndCreatedAtAfter(
            String userId, TriggerType category, String candidateType, RecommendationStatus status, Instant after);

    long countByUserIdAndCandidateTypeAndStatus(String userId, String candidateType, RecommendationStatus status);
}
