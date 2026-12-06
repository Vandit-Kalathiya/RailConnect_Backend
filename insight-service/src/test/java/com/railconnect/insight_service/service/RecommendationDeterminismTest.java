package com.railconnect.insight_service.service;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.dto.ai.RecommendationResponse;
import com.railconnect.insight_service.dto.ai.TrainRecommendation;
import com.railconnect.insight_service.event.InsightEventPublisher;
import com.railconnect.insight_service.repository.TravelRecommendationRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Guards two rules for AI-assisted recommendations:
 * <ol>
 *   <li>Every recommended train must exist in the catalog candidate set (no invented trains).</li>
 *   <li>Final ordering is deterministic and never taken from the model's output order.</li>
 * </ol>
 * The regression these tests exist for: the service returned the model's list verbatim, so the
 * model both selected and ordered the results, and could introduce trains the catalog never returned.
 */
@ExtendWith(MockitoExtension.class)
class RecommendationDeterminismTest {

    @Mock
    private TravelRecommendationRepository recommendationRepository;
    @Mock
    private InsightEventPublisher insightEventPublisher;
    @Mock
    private AiChatService aiChatService;
    @Mock
    private CatalogServiceClient catalogServiceClient;

    private AiProperties aiProperties;
    private RecommendationServiceImpl service;

    // Three real candidates with deliberately different durations.
    private static final CatalogServiceClient.TrainSearchResult FAST =
            new CatalogServiceClient.TrainSearchResult("id-fast", "12002", "Shatabdi", "SHATABDI",
                    "NDLS", "MMCT", "06:00", "14:00", 480, List.of());
    private static final CatalogServiceClient.TrainSearchResult SLOW =
            new CatalogServiceClient.TrainSearchResult("id-slow", "12952", "Rajdhani", "RAJDHANI",
                    "NDLS", "MMCT", "16:00", "08:00", 960, List.of());
    private static final CatalogServiceClient.TrainSearchResult MID =
            new CatalogServiceClient.TrainSearchResult("id-mid", "12001", "Duronto", "DURONTO",
                    "NDLS", "MMCT", "10:00", "22:00", 720, List.of());

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        service = new RecommendationServiceImpl(recommendationRepository, insightEventPublisher,
                aiChatService, new AiOutputValidator(Validation.buildDefaultValidatorFactory().getValidator()),
                aiProperties, catalogServiceClient);

        lenient().when(recommendationRepository.findByUserIdOrderByMatchScoreDesc(anyString()))
                .thenReturn(List.of());
        lenient().when(recommendationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private void candidatesAre(CatalogServiceClient.TrainSearchResult... results) {
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(List.of(results)));
    }

    private void aiReturns(TrainRecommendation... recs) {
        when(aiChatService.generateStructured(anyString(), anyString(), eq(RecommendationResponse.class)))
                .thenReturn(new RecommendationResponse(List.of(recs)));
    }

    private static TrainRecommendation rec(String trainId, String number, String name) {
        return new TrainRecommendation(trainId, number, name, "NDLS", "MMCT", 0.9, "AI reason.");
    }

    // ---------------------------------------------------------------- deterministic ordering

    @Test
    void modelOutputOrderIsIgnoredAndShortestDurationRanksFirst() {
        candidatesAre(FAST, SLOW, MID);
        // Model deliberately returns them worst-first.
        aiReturns(rec("id-slow", "12952", "Rajdhani"),
                  rec("id-mid", "12001", "Duronto"),
                  rec("id-fast", "12002", "Shatabdi"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertEquals("12002", results.get(0).getTrainNumber(), "shortest duration must rank first");
        assertEquals("12001", results.get(1).getTrainNumber());
        assertEquals("12952", results.get(2).getTrainNumber());
    }

    @Test
    void orderingIsIdenticalWhenModelOrderIsReversed() {
        candidatesAre(FAST, SLOW, MID);
        aiReturns(rec("id-fast", "12002", "Shatabdi"),
                  rec("id-mid", "12001", "Duronto"),
                  rec("id-slow", "12952", "Rajdhani"));
        List<RecommendationDto> ascending = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        setUp();
        candidatesAre(FAST, SLOW, MID);
        aiReturns(rec("id-slow", "12952", "Rajdhani"),
                  rec("id-mid", "12001", "Duronto"),
                  rec("id-fast", "12002", "Shatabdi"));
        List<RecommendationDto> descending = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertEquals(ascending.get(0).getTrainNumber(), descending.get(0).getTrainNumber(),
                "final order must not depend on the model's ordering");
        assertEquals(ascending.get(1).getTrainNumber(), descending.get(1).getTrainNumber());
        assertEquals(ascending.get(2).getTrainNumber(), descending.get(2).getTrainNumber());
    }

    @Test
    void aiOrderedResultMatchesDeterministicFallbackOrder() {
        candidatesAre(FAST, SLOW, MID);
        aiReturns(rec("id-slow", "12952", "Rajdhani"), rec("id-fast", "12002", "Shatabdi"));
        List<RecommendationDto> withAi = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        setUp();
        candidatesAre(FAST, SLOW, MID);
        when(aiChatService.generateStructured(anyString(), anyString(), eq(RecommendationResponse.class)))
                .thenThrow(new AiUnavailableException("disabled"));
        List<RecommendationDto> withoutAi = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        // The same comparator governs both paths, so the leading entry agrees.
        assertEquals(withoutAi.get(0).getTrainNumber(), withAi.get(0).getTrainNumber(),
                "AI-assisted and rule-based paths must agree on the top recommendation");
    }

    // ---------------------------------------------------------------- no invented trains

    @Test
    void recommendationsForTrainsNotInTheCatalogAreDiscarded() {
        candidatesAre(FAST, SLOW);
        // The middle entry is a hallucinated train that the catalog never returned.
        aiReturns(rec("id-fast", "12002", "Shatabdi"),
                  rec("id-ghost", "99999", "Phantom Express"),
                  rec("id-slow", "12952", "Rajdhani"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertTrue(results.stream().noneMatch(r -> "99999".equals(r.getTrainNumber())),
                "a train absent from the catalog candidates must never be returned");
        assertTrue(results.stream().noneMatch(r -> "Phantom Express".equals(r.getTrainName())));
        assertEquals(2, results.size());
    }

    @Test
    void whenEveryRecommendationIsHallucinatedTheDeterministicListIsUsed() {
        candidatesAre(FAST, SLOW, MID);
        aiReturns(rec("id-ghost-a", "11111", "Ghost A"), rec("id-ghost-b", "22222", "Ghost B"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertFalse(results.isEmpty());
        assertTrue(results.stream().noneMatch(r -> r.getTrainNumber().startsWith("11111")),
                "hallucinated entries must not survive");
        assertEquals("12002", results.get(0).getTrainNumber(),
                "the deterministic ranking of real candidates must be used instead");
    }

    @Test
    void trainIdIsTheGroundingKeySoAMatchingNumberAloneIsNotEnough() {
        candidatesAre(FAST);
        // Correct train number and name, but an id the catalog never issued.
        aiReturns(rec("id-not-from-catalog", "12002", "Shatabdi"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertTrue(results.stream().noneMatch(r -> "id-not-from-catalog".equals(r.getTrainId())),
                "grounding must be decided on trainId, not on a coincidentally matching number");
    }

    // ---------------------------------------------------------------- bounds

    @Test
    void atMostThreeRecommendationsAreReturned() {
        CatalogServiceClient.TrainSearchResult a = new CatalogServiceClient.TrainSearchResult(
                "id-a", "10001", "A", "T", "NDLS", "MMCT", "01:00", "02:00", 60, List.of());
        CatalogServiceClient.TrainSearchResult b = new CatalogServiceClient.TrainSearchResult(
                "id-b", "10002", "B", "T", "NDLS", "MMCT", "01:00", "03:00", 120, List.of());
        CatalogServiceClient.TrainSearchResult c = new CatalogServiceClient.TrainSearchResult(
                "id-c", "10003", "C", "T", "NDLS", "MMCT", "01:00", "04:00", 180, List.of());
        CatalogServiceClient.TrainSearchResult d = new CatalogServiceClient.TrainSearchResult(
                "id-d", "10004", "D", "T", "NDLS", "MMCT", "01:00", "05:00", 240, List.of());
        candidatesAre(a, b, c, d);
        aiReturns(rec("id-a", "10001", "A"), rec("id-b", "10002", "B"),
                  rec("id-c", "10003", "C"), rec("id-d", "10004", "D"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertEquals(3, results.size());
    }

    @Test
    void emptyCandidateSetDoesNotProduceInventedRecommendations() {
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(List.of()));
        aiReturns(rec("id-ghost", "99999", "Phantom Express"));

        List<RecommendationDto> results = service.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A");

        assertTrue(results.stream().noneMatch(r -> "99999".equals(r.getTrainNumber())),
                "with no catalog candidates nothing may be recommended");
    }
}
