package com.railconnect.insight_service.repository;

import com.railconnect.insight_service.entity.TravelRecommendation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TravelRecommendationRepository extends JpaRepository<TravelRecommendation, String> {

    List<TravelRecommendation> findByUserIdOrderByMatchScoreDesc(String userId);

    void deleteByUserId(String userId);
}
