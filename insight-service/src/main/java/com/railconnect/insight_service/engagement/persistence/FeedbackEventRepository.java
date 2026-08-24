package com.railconnect.insight_service.engagement.persistence;

import com.railconnect.insight_service.engagement.feedback.FeedbackType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FeedbackEventRepository extends JpaRepository<FeedbackEventEntity, String> {

    Optional<FeedbackEventEntity> findByRecommendationIdAndType(String recommendationId, FeedbackType type);

    @Query("select count(f) from FeedbackEventEntity f join RecommendationEntity r on r.id = f.recommendationId "
            + "where r.userId = :userId and r.candidateType = :candidateType and f.type = :type")
    long countByUserIdAndCandidateTypeAndType(@Param("userId") String userId, @Param("candidateType") String candidateType,
                                               @Param("type") FeedbackType type);
}
