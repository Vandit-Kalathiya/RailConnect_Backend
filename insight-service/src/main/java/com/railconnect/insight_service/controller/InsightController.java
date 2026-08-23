package com.railconnect.insight_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.insight_service.dto.AnalyticsDashboardDto;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.service.AiConciergeService;
import com.railconnect.insight_service.service.AnalyticsService;
import com.railconnect.insight_service.service.DelayPredictionService;
import com.railconnect.insight_service.service.PricingPredictionService;
import com.railconnect.insight_service.service.RecommendationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
public class InsightController {

    private final AiConciergeService conciergeService;
    private final PricingPredictionService pricingService;
    private final DelayPredictionService delayService;
    private final RecommendationService recommendationService;
    private final AnalyticsService analyticsService;

    public InsightController(AiConciergeService conciergeService,
                             PricingPredictionService pricingService,
                             DelayPredictionService delayService,
                             RecommendationService recommendationService,
                             AnalyticsService analyticsService) {
        this.conciergeService = conciergeService;
        this.pricingService = pricingService;
        this.delayService = delayService;
        this.recommendationService = recommendationService;
        this.analyticsService = analyticsService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<ChatResponse>> chat(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @Valid @RequestBody ChatRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        ChatResponse response = conciergeService.chat(userId, request);
        return ResponseEntity.ok(ApiResponse.success(response, "AI Concierge response generated successfully", correlationId));
    }

    @GetMapping("/recommendations")
    public ResponseEntity<ApiResponse<List<RecommendationDto>>> getRecommendations(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<RecommendationDto> recommendations = recommendationService.getRecommendationsForUser(userId);
        return ResponseEntity.ok(ApiResponse.success(recommendations, "Recommendations retrieved successfully", correlationId));
    }

    @PostMapping("/predict/price")
    public ResponseEntity<ApiResponse<PricingPredictionResponse>> predictPrice(
            @RequestBody PricingPredictionRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        PricingPredictionResponse response = pricingService.predictPrice(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Dynamic pricing predicted successfully", correlationId));
    }

    @GetMapping("/predict/delay")
    public ResponseEntity<ApiResponse<DelayPredictionResponse>> predictDelay(
            @RequestParam String trainNumber,
            @RequestParam String origin,
            @RequestParam String destination,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        DelayPredictionResponse response = delayService.predictDelay(trainNumber, origin, destination);
        return ResponseEntity.ok(ApiResponse.success(response, "Delay prediction generated successfully", correlationId));
    }

    @GetMapping("/analytics/dashboard")
    @com.railconnect.common.annotation.RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
    public ResponseEntity<ApiResponse<AnalyticsDashboardDto>> getAnalyticsDashboard(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AnalyticsDashboardDto dashboard = analyticsService.getAnalyticsDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard, "Analytics dashboard retrieved successfully", correlationId));
    }
}
