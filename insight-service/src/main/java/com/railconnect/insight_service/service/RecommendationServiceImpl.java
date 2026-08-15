package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.entity.TravelRecommendation;
import com.railconnect.insight_service.repository.TravelRecommendationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class RecommendationServiceImpl implements RecommendationService {

    private final TravelRecommendationRepository recommendationRepository;

    public RecommendationServiceImpl(TravelRecommendationRepository recommendationRepository) {
        this.recommendationRepository = recommendationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecommendationDto> getRecommendationsForUser(String userId) {
        List<TravelRecommendation> saved = recommendationRepository.findByUserIdOrderByMatchScoreDesc(userId);
        if (!saved.isEmpty()) {
            return saved.stream().map(this::mapToDto).collect(Collectors.toList());
        }

        // Default smart recommendations
        List<RecommendationDto> defaults = new ArrayList<>();
        defaults.add(new RecommendationDto("train-1", "12951", "Mumbai Rajdhani", "NDLS", "MMCT", 0.95, "Fastest transit route with 95% on-time rating"));
        defaults.add(new RecommendationDto("train-2", "22436", "Vande Bharat Express", "NDLS", "BSB", 0.92, "High-speed comfortable day express"));
        defaults.add(new RecommendationDto("train-3", "12004", "Shatabdi Express", "NDLS", "LKO", 0.88, "Top rated executive catering & punctuality"));
        return defaults;
    }

    private RecommendationDto mapToDto(TravelRecommendation r) {
        return new RecommendationDto(
                r.getTrainId(),
                r.getTrainNumber(),
                r.getTrainName(),
                r.getOrigin(),
                r.getDestination(),
                r.getMatchScore(),
                r.getReason()
        );
    }
}
