package com.railconnect.insight_service.service;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.ai.tools.RailwayTools;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.dto.ai.DelayPrediction;
import com.railconnect.insight_service.dto.ai.PricingInsight;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.event.InsightEventPublisher;
import com.railconnect.insight_service.event.consumer.OperationalSignalService;
import com.railconnect.insight_service.repository.ChatConversationRepository;
import com.railconnect.insight_service.repository.ChatMessageRepository;
import com.railconnect.insight_service.repository.TravelRecommendationRepository;
import com.railconnect.insight_service.telemetry.InfluxTelemetryQueryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InsightServiceTest {

    @Mock
    private ChatConversationRepository conversationRepository;
    @Mock
    private ChatMessageRepository messageRepository;
    @Mock
    private TravelRecommendationRepository recommendationRepository;
    @Mock
    private InsightEventPublisher insightEventPublisher;
    @Mock
    private AiChatService aiChatService;
    @Mock
    private RailwayTools railwayTools;
    @Mock
    private CatalogServiceClient catalogServiceClient;
    @Mock
    private OperationalSignalService operationalSignalService;
    @Mock
    private InfluxTelemetryQueryService influxTelemetryQueryService;

    private AiOutputValidator aiOutputValidator;
    private AiProperties aiProperties;

    private AiConciergeServiceImpl conciergeService;
    private PricingPredictionServiceImpl pricingService;
    private DelayPredictionServiceImpl delayService;
    private RecommendationServiceImpl recommendationService;

    @BeforeEach
    void setUp() {
        aiOutputValidator = new AiOutputValidator(Validation.buildDefaultValidatorFactory().getValidator());
        aiProperties = new AiProperties();

        var toolCallerContext = new com.railconnect.insight_service.ai.tools.ToolCallerContext();
        var aiToolPolicy = new com.railconnect.insight_service.ai.policy.AiToolPolicy(railwayTools);
        var aiPolicyService = new com.railconnect.insight_service.ai.policy.AiPolicyService(
                new com.railconnect.insight_service.ai.policy.AiIntentClassifier(),
                aiToolPolicy, aiProperties, java.time.Duration.ofSeconds(30), 5, 8000);

        conciergeService = new AiConciergeServiceImpl(conversationRepository, messageRepository, railwayTools, aiChatService, aiProperties, toolCallerContext, aiPolicyService);
        pricingService = new PricingPredictionServiceImpl(aiChatService, aiOutputValidator, aiProperties, insightEventPublisher, catalogServiceClient);
        delayService = new DelayPredictionServiceImpl(insightEventPublisher, aiChatService, aiOutputValidator, aiProperties, operationalSignalService, influxTelemetryQueryService);
        recommendationService = new RecommendationServiceImpl(recommendationRepository, insightEventPublisher, aiChatService, aiOutputValidator, aiProperties, catalogServiceClient);
    }

    @Test
    void chat_returnsAssistantReplyAndInvokedTools() {
        ChatConversation conversation = new ChatConversation("conv-1", "user-1", "PNR query");
        when(conversationRepository.findByIdAndUserId("conv-1", "user-1")).thenReturn(Optional.of(conversation));
        when(messageRepository.save(any(ChatMessage.class))).thenReturn(new ChatMessage());
        when(aiChatService.chat(eq("conv-1"), anyString(), any())).thenReturn("PNR 2849102847 is CONFIRMED.");
        when(railwayTools.drainInvokedTools()).thenReturn(List.of("checkPnrStatus"));

        ChatResponse response = conciergeService.chat("user-1", new ChatRequest("conv-1", "What is status of my PNR 2849102847?"));

        assertNotNull(response);
        assertEquals("PNR 2849102847 is CONFIRMED.", response.getReply());
        assertEquals(List.of("checkPnrStatus"), response.getToolsExecuted());
    }

    @Test
    void chat_degradesGracefullyWhenAiUnavailable() {
        ChatConversation conversation = new ChatConversation("conv-2", "user-1", "hi");
        when(conversationRepository.findByIdAndUserId("conv-2", "user-1")).thenReturn(Optional.of(conversation));
        when(messageRepository.save(any(ChatMessage.class))).thenReturn(new ChatMessage());
        when(aiChatService.chat(eq("conv-2"), anyString(), any())).thenThrow(new AiUnavailableException("no provider"));

        // The message must be in scope, otherwise policy refuses the turn before the model call
        // and the degradation path under test is never reached.
        ChatResponse response = conciergeService.chat("user-1",
                new ChatRequest("conv-2", "Which trains run from NDLS to BCT?"));

        assertNotNull(response.getReply());
        assertFalse(response.getReply().isBlank());
        assertEquals(List.of(), response.getToolsExecuted());
    }

    @Test
    void predictPrice_usesAiStructuredOutputWhenAvailable() {
        when(aiChatService.generateStructured(anyString(), anyString(), eq(PricingInsight.class)))
                .thenReturn(new PricingInsight(1.3, "HIGH", "Book soon, demand rising."));

        PricingPredictionRequest request = new PricingPredictionRequest(
                "train-1", "12951", "NDLS", "MMCT", LocalDate.now().plusDays(2), "3A", BigDecimal.valueOf(1500.00));

        PricingPredictionResponse response = pricingService.predictPrice(request);

        assertEquals(1.3, response.getSurgeMultiplier());
        assertEquals("HIGH", response.getDemandLevel());
    }

    @Test
    void predictPrice_fallsBackToRuleBasedEstimateWhenAiUnavailable() {
        when(aiChatService.generateStructured(anyString(), anyString(), eq(PricingInsight.class)))
                .thenThrow(new AiUnavailableException("no provider"));

        PricingPredictionRequest request = new PricingPredictionRequest(
                "train-1", "12951", "NDLS", "MMCT", LocalDate.now().plusDays(10), "3A", BigDecimal.valueOf(1500.00));

        PricingPredictionResponse response = pricingService.predictPrice(request);

        assertEquals(1.0, response.getSurgeMultiplier());
        assertEquals("LOW", response.getDemandLevel());
    }

    @Test
    void predictDelay_usesModelWhenHistoricalTelemetryExists() {
        // A model estimate is only acceptable when there is something real to reason from;
        // with no signal AND no history the service reports insufficient data instead.
        when(operationalSignalService.latestDelay("12951")).thenReturn(Optional.empty());
        when(influxTelemetryQueryService.describeRecentDelayTrend("12951"))
                .thenReturn(Optional.of("Historically delayed ~5 minutes on this corridor."));
        when(aiChatService.generateStructured(anyString(), anyString(), eq(DelayPrediction.class)))
                .thenReturn(new DelayPrediction(5, "LOW", 0.94, "High priority corridor."));

        DelayPredictionResponse response = delayService.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("LOW", response.getDelayRisk());
        assertEquals(0.94, response.getOnTimeProbability());
        assertEquals("MODEL_ASSISTED", response.getMethod());
        assertEquals("AVAILABLE", response.getStatus());
    }

    @Test
    void predictDelay_reportsInsufficientDataWhenNoSignalAndNoHistory() {
        when(operationalSignalService.latestDelay("12951")).thenReturn(Optional.empty());
        when(influxTelemetryQueryService.describeRecentDelayTrend("12951")).thenReturn(Optional.empty());

        DelayPredictionResponse response = delayService.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("INSUFFICIENT_DATA", response.getStatus());
        assertEquals(0, response.getEstimatedDelayMinutes());
        assertEquals("UNKNOWN", response.getDelayRisk());
    }

    @Test
    void predictDelay_fallsBackToLiveSignalWhenAiUnavailable() {
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 45, java.time.Instant.now())));
        when(influxTelemetryQueryService.describeRecentDelayTrend("12951")).thenReturn(Optional.empty());
        when(aiChatService.generateStructured(anyString(), anyString(), eq(DelayPrediction.class)))
                .thenThrow(new AiUnavailableException("no provider"));

        DelayPredictionResponse response = delayService.predictDelay("12951", "NDLS", "MMCT");

        assertEquals(45, response.getEstimatedDelayMinutes());
        assertEquals("HIGH", response.getDelayRisk());
    }

    @Test
    void getRecommendations_generatesFromCatalogWhenNoneSaved() {
        when(recommendationRepository.findByUserIdOrderByMatchScoreDesc("user-1")).thenReturn(Collections.emptyList());
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString())).thenReturn(Optional.of(List.of(
                new CatalogServiceClient.TrainSearchResult("train-1", "12951", "Mumbai Rajdhani", "RAJDHANI",
                        "NDLS", "MMCT", "16:55", "08:35", 940, List.of()))));
        when(aiChatService.generateStructured(anyString(), anyString(), any())).thenThrow(new AiUnavailableException("disabled"));

        List<RecommendationDto> recommendations = recommendationService.getRecommendationsForUser("user-1");

        assertNotNull(recommendations);
        assertFalse(recommendations.isEmpty());
        assertEquals("12951", recommendations.get(0).getTrainNumber());
    }
}
