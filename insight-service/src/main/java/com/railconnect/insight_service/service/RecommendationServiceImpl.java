package com.railconnect.insight_service.service;

import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.dto.ai.RecommendationResponse;
import com.railconnect.insight_service.dto.ai.TrainRecommendation;
import com.railconnect.insight_service.entity.TravelRecommendation;
import com.railconnect.insight_service.event.InsightEventPublisher;
import com.railconnect.insight_service.repository.TravelRecommendationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RecommendationServiceImpl implements RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationServiceImpl.class);

    /** Maximum recommendations returned to a caller. */
    private static final int MAX_RECOMMENDATIONS = 3;

    /** Sort sentinel for a train whose duration is unknown, so it ranks last rather than first. */
    private static final int UNKNOWN_DURATION = Integer.MAX_VALUE;

    private final TravelRecommendationRepository recommendationRepository;
    private final InsightEventPublisher insightEventPublisher;
    private final AiChatService aiChatService;
    private final AiOutputValidator aiOutputValidator;
    private final AiProperties aiProperties;
    private final CatalogServiceClient catalogServiceClient;

    public RecommendationServiceImpl(TravelRecommendationRepository recommendationRepository,
                                     InsightEventPublisher insightEventPublisher,
                                     AiChatService aiChatService,
                                     AiOutputValidator aiOutputValidator,
                                     AiProperties aiProperties,
                                     CatalogServiceClient catalogServiceClient) {
        this.recommendationRepository = recommendationRepository;
        this.insightEventPublisher = insightEventPublisher;
        this.aiChatService = aiChatService;
        this.aiOutputValidator = aiOutputValidator;
        this.aiProperties = aiProperties;
        this.catalogServiceClient = catalogServiceClient;
    }

    @Override
    @Transactional
    public List<RecommendationDto> getRecommendationsForUser(String userId) {
        List<TravelRecommendation> saved = recommendationRepository.findByUserIdOrderByMatchScoreDesc(userId);
        if (!saved.isEmpty()) {
            return saved.stream().map(this::mapToDto).collect(Collectors.toList());
        }
        return generateRecommendationsForUser(userId, "NDLS", "MMCT", "3A");
    }

    @Override
    @Transactional
    public List<RecommendationDto> generateRecommendationsForUser(String userId, String preferredOrigin, String preferredDestination, String travelClass) {
        String origin = preferredOrigin != null ? preferredOrigin : "NDLS";
        String destination = preferredDestination != null ? preferredDestination : "MMCT";
        String cls = travelClass != null ? travelClass : "3A";
        String searchDate = LocalDate.now().plusDays(7).toString();

        // Ground the AI in real catalog candidates rather than letting it invent trains.
        List<CatalogServiceClient.TrainSearchResult> candidates = catalogServiceClient
                .searchTrains(origin, destination, searchDate)
                .orElseGet(List::of);

        List<RecommendationDto> results = aiProperties.getFeatures().isRecommendationsEnabled()
                ? aiRankedRecommendations(userId, origin, destination, cls, candidates)
                : deterministicRecommendations(candidates, origin, destination);

        if (userId != null && !userId.isBlank()) {
            recommendationRepository.deleteByUserId(userId);
            for (RecommendationDto dto : results) {
                recommendationRepository.save(new TravelRecommendation(
                        UUID.randomUUID().toString(), userId,
                        dto.getTrainId() != null ? dto.getTrainId() : "train-" + dto.getTrainNumber(),
                        dto.getTrainNumber(), dto.getTrainName(), dto.getOrigin(), dto.getDestination(),
                        dto.getMatchScore(), dto.getReason()));
            }
        }

        if (!results.isEmpty()) {
            RecommendationDto top = results.get(0);
            InsightEventPayload payload = new InsightEventPayload(
                    UUID.randomUUID().toString(), userId, "RECOMMENDATION",
                    "Recommended Train: " + top.getTrainName() + " (" + top.getTrainNumber() + ")",
                    top.getReason(), "TRAVEL",
                    Map.of("trainNumber", top.getTrainNumber(), "matchScore", top.getMatchScore(),
                            "origin", top.getOrigin(), "destination", top.getDestination()),
                    "INFO");
            insightEventPublisher.publishRecommendationGenerated(userId, payload);
        }

        return results;
    }

    /**
     * Uses the model to score and explain candidates, but never to decide the final order.
     * <p>
     * Two guards, both required by the blueprint:
     * <ol>
     *   <li><b>Grounding.</b> Any recommendation whose train is not in the supplied candidate set is
     *       discarded, so the model cannot introduce a train that the catalog never returned.</li>
     *   <li><b>Deterministic ordering.</b> Surviving entries are re-sorted by the deterministic
     *       comparator, so the displayed order never depends on model output ordering.</li>
     * </ol>
     */
    private List<RecommendationDto> aiRankedRecommendations(String userId, String origin, String destination,
                                                              String travelClass, List<CatalogServiceClient.TrainSearchResult> candidates) {
        try {
            RecommendationResponse aiResponse = aiOutputValidator.requireValid(aiChatService.generateStructured(
                    systemPrompt(), userPrompt(userId, origin, destination, travelClass, candidates), RecommendationResponse.class));

            List<RecommendationDto> grounded = aiResponse.recommendations().stream()
                    .filter(rec -> isGroundedInCandidates(rec, candidates))
                    .map(this::mapToDto)
                    .collect(Collectors.toCollection(ArrayList::new));

            if (grounded.isEmpty()) {
                log.warn("AI returned no recommendations matching the catalog candidates; using deterministic ranking.");
                return deterministicRecommendations(candidates, origin, destination);
            }

            // The model's ordering is discarded: ranking is a deterministic concern.
            grounded.sort(deterministicOrder(candidates));
            return grounded.stream().limit(MAX_RECOMMENDATIONS).toList();
        } catch (AiUnavailableException ex) {
            log.warn("Recommendation AI unavailable, falling back to catalog-ranked list: {}", ex.getMessage());
            return deterministicRecommendations(candidates, origin, destination);
        } catch (RuntimeException ex) {
            log.warn("Recommendation AI failed, falling back to catalog-ranked list: {}", ex.getMessage());
            return deterministicRecommendations(candidates, origin, destination);
        }
    }

    /**
     * A recommendation is grounded only when its trainId matches a candidate the catalog returned.
     * Comparison is on trainId, the catalog's own identifier, so a hallucinated name or number
     * cannot pass by coincidence.
     */
    private boolean isGroundedInCandidates(TrainRecommendation rec, List<CatalogServiceClient.TrainSearchResult> candidates) {
        if (rec == null || rec.trainId() == null) {
            return false;
        }
        boolean grounded = candidates.stream()
                .anyMatch(c -> rec.trainId().equals(c.trainId()));
        if (!grounded) {
            log.warn("Discarding AI recommendation for train '{}' ({}): not present in catalog candidates.",
                    rec.trainNumber(), rec.trainId());
        }
        return grounded;
    }

    private String systemPrompt() {
        return """
                You are the RailConnect AI Personalized Travel Recommendation Engine.
                Rank and explain the best options strictly from the candidate trains supplied by the user
                (real catalog data) - never invent a train that was not listed. Return up to 3
                recommendations with a matchScore between 0.0 and 1.0 and a short reason grounded in the
                supplied schedule/duration/type data.
                """;
    }

    private String userPrompt(String userId, String origin, String destination, String travelClass,
                               List<CatalogServiceClient.TrainSearchResult> candidates) {
        String candidateText = candidates.isEmpty()
                ? "No live candidate trains were returned by the catalog service for this route/date."
                : candidates.stream()
                        .map(t -> "%s|%s|%s|%s->%s|dep %s|arr %s|%d min".formatted(
                                t.trainId(), t.trainNumber(), t.trainName(), t.originStationCode(),
                                t.destinationStationCode(), t.departureTime(), t.arrivalTime(), t.durationMinutes()))
                        .collect(Collectors.joining("; "));

        return String.format(
                "Passenger ID: %s, Preferred Corridor: %s to %s, Preferred Class: %s. Candidate trains (id|number|name|route|dep|arr|duration): %s",
                userId != null ? userId : "guest-user", origin, destination, travelClass, candidateText);
    }

    /**
     * Deterministic ranking used whenever AI is disabled, unavailable, or produced nothing usable.
     * Ordering is by shortest journey duration; the AI path applies the same comparator so a
     * recommendation list is ordered identically regardless of whether the model contributed.
     */
    private List<RecommendationDto> deterministicRecommendations(List<CatalogServiceClient.TrainSearchResult> candidates,
                                                                   String origin, String destination) {
        if (candidates.isEmpty()) {
            return List.of(new RecommendationDto("unknown", "N/A", "No live trains found",
                    origin, destination, 0.0, "No catalog data is currently available for this route."));
        }
        List<CatalogServiceClient.TrainSearchResult> ranked = new ArrayList<>(candidates);
        ranked.sort(Comparator.comparingInt(t -> orZero(t.durationMinutes())));
        return ranked.stream().limit(MAX_RECOMMENDATIONS).map(t -> new RecommendationDto(
                        t.trainId(), t.trainNumber(), t.trainName(), t.originStationCode(), t.destinationStationCode(),
                        0.7, "Rule-based ranking by shortest journey duration (AI unavailable)."))
                .toList();
    }

    /**
     * The single ordering rule for recommendation output: shortest journey duration first, then
     * train number as a stable tie-break so equal durations never reorder between requests.
     * <p>
     * Duration is resolved from the candidate list rather than the DTO, because
     * {@link RecommendationDto} carries no duration field and the model must not be able to
     * influence ranking by reporting one.
     */
    private static Comparator<RecommendationDto> deterministicOrder(
            List<CatalogServiceClient.TrainSearchResult> candidates) {
        Map<String, Integer> durationByTrainId = candidates.stream()
                .filter(c -> c.trainId() != null)
                .collect(Collectors.toMap(
                        CatalogServiceClient.TrainSearchResult::trainId,
                        c -> orZero(c.durationMinutes()),
                        (a, b) -> a));

        return Comparator
                .comparingInt((RecommendationDto dto) ->
                        durationByTrainId.getOrDefault(dto.getTrainId(), UNKNOWN_DURATION))
                .thenComparing(dto -> dto.getTrainNumber() == null ? "" : dto.getTrainNumber());
    }

    private RecommendationDto mapToDto(TrainRecommendation r) {
        return new RecommendationDto(r.trainId(), r.trainNumber(), r.trainName(), r.origin(), r.destination(), r.matchScore(), r.reason());
    }

    private RecommendationDto mapToDto(TravelRecommendation r) {
        return new RecommendationDto(r.getTrainId(), r.getTrainNumber(), r.getTrainName(), r.getOrigin(),
                r.getDestination(), r.getMatchScore(), r.getReason());
    }

    private static int orZero(Integer value) {
        return value != null ? value : Integer.MAX_VALUE;
    }
}
