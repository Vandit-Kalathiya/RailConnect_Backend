package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.repository.ChatConversationRepository;
import com.railconnect.insight_service.repository.ChatMessageRepository;
import com.railconnect.insight_service.repository.TravelRecommendationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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
    private com.railconnect.insight_service.event.InsightEventPublisher insightEventPublisher;

    private AiToolRegistry toolRegistry;
    private AiConciergeServiceImpl conciergeService;
    private PricingPredictionServiceImpl pricingService;
    private DelayPredictionServiceImpl delayService;
    private RecommendationServiceImpl recommendationService;

    @BeforeEach
    void setUp() {
        toolRegistry = new AiToolRegistry();
        conciergeService = new AiConciergeServiceImpl(conversationRepository, messageRepository, toolRegistry);
        pricingService = new PricingPredictionServiceImpl();
        delayService = new DelayPredictionServiceImpl(insightEventPublisher);
        recommendationService = new RecommendationServiceImpl(recommendationRepository, insightEventPublisher);
    }

    @Test
    void testChatWithPnrToolExecution() {
        ChatConversation conversation = new ChatConversation("conv-1", "user-1", "PNR query");
        when(conversationRepository.save(any(ChatConversation.class))).thenReturn(conversation);
        when(messageRepository.save(any(ChatMessage.class))).thenReturn(new ChatMessage());

        ChatRequest request = new ChatRequest(null, "What is status of my PNR 2849102847?");
        ChatResponse response = conciergeService.chat("user-1", request);

        assertNotNull(response);
        assertTrue(response.getToolsExecuted().contains("PnrStatusTool"));
        assertTrue(response.getReply().contains("CONFIRMED"));
    }

    @Test
    void testPricingPrediction() {
        PricingPredictionRequest request = new PricingPredictionRequest(
                "train-1", "12951", "NDLS", "MMCT", LocalDate.now().plusDays(1), "3A", BigDecimal.valueOf(1500.00)
        );

        PricingPredictionResponse response = pricingService.predictPrice(request);

        assertNotNull(response);
        assertTrue(response.getSurgeMultiplier() > 1.0);
        assertEquals("PEAK", response.getDemandLevel());
    }

    @Test
    void testDelayPrediction() {
        DelayPredictionResponse response = delayService.predictDelay("12951", "NDLS", "MMCT");

        assertNotNull(response);
        assertEquals("LOW", response.getDelayRisk());
        assertTrue(response.getOnTimeProbability() >= 0.90);
    }

    @Test
    void testGetRecommendations() {
        when(recommendationRepository.findByUserIdOrderByMatchScoreDesc("user-1"))
                .thenReturn(Collections.emptyList());

        List<RecommendationDto> recommendations = recommendationService.getRecommendationsForUser("user-1");

        assertNotNull(recommendations);
        assertFalse(recommendations.isEmpty());
        assertEquals("12951", recommendations.get(0).getTrainNumber());
    }
}
