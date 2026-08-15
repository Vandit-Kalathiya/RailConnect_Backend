package com.railconnect.insight_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.service.AiConciergeService;
import com.railconnect.insight_service.service.AnalyticsService;
import com.railconnect.insight_service.service.DelayPredictionService;
import com.railconnect.insight_service.service.PricingPredictionService;
import com.railconnect.insight_service.service.RecommendationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InsightControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AiConciergeService conciergeService;

    @Mock
    private PricingPredictionService pricingService;

    @Mock
    private DelayPredictionService delayService;

    @Mock
    private RecommendationService recommendationService;

    @Mock
    private AnalyticsService analyticsService;

    @InjectMocks
    private InsightController insightController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(insightController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void testChatEndpoint() throws Exception {
        ChatRequest request = new ChatRequest("conv-1", "Check PNR 2849102847");
        ChatResponse response = new ChatResponse("conv-1", "PNR is confirmed.", Collections.singletonList("PnrStatusTool"));

        when(conciergeService.chat(eq("user-1"), any(ChatRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reply").value("PNR is confirmed."))
                .andExpect(jsonPath("$.data.toolsExecuted[0]").value("PnrStatusTool"));
    }

    @Test
    void testDelayPredictionEndpoint() throws Exception {
        DelayPredictionResponse response = new DelayPredictionResponse("12951", "NDLS", "MMCT", 5, "LOW", 0.94, "On track");

        when(delayService.predictDelay("12951", "NDLS", "MMCT")).thenReturn(response);

        mockMvc.perform(get("/api/v1/ai/predict/delay")
                        .param("trainNumber", "12951")
                        .param("origin", "NDLS")
                        .param("destination", "MMCT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.delayRisk").value("LOW"));
    }

    @Test
    void testRecommendationsEndpoint() throws Exception {
        RecommendationDto dto = new RecommendationDto("train-1", "12951", "Rajdhani Express", "NDLS", "MMCT", 0.95, "Fastest transit");
        when(recommendationService.getRecommendationsForUser("user-1")).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/v1/ai/recommendations")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].trainNumber").value("12951"));
    }
}
