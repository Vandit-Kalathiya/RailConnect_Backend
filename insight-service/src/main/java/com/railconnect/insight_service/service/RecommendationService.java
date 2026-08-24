package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.RecommendationDto;

import java.util.List;

public interface RecommendationService {

    List<RecommendationDto> getRecommendationsForUser(String userId);

    List<RecommendationDto> generateRecommendationsForUser(String userId, String preferredOrigin, String preferredDestination, String travelClass);
}
