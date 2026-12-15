package com.railconnect.insight_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.common.context.UserContext;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.dto.AiAvailabilityDto;
import com.railconnect.insight_service.dto.AiOperationalInsightDto;
import com.railconnect.insight_service.dto.AiProviderStatusDto;
import com.railconnect.insight_service.dto.AnalyticsDashboardDto;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.service.AiConciergeService;
import com.railconnect.insight_service.service.AnalyticsService;
import com.railconnect.insight_service.service.DelayPredictionService;
import com.railconnect.insight_service.service.PricingPredictionService;
import com.railconnect.insight_service.service.RecommendationService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.railconnect.insight_service.ai.rag.KnowledgeBaseIngestionService;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@RestController
@RequestMapping("/api/v1/ai")
public class InsightController {

    private static final Logger log = LoggerFactory.getLogger(InsightController.class);
    private static final long RAG_REINGEST_COOLDOWN_MS = 60_000L;

    private final AiConciergeService conciergeService;
    private final PricingPredictionService pricingService;
    private final DelayPredictionService delayService;
    private final RecommendationService recommendationService;
    private final AnalyticsService analyticsService;
    private final AiChatService aiChatService;
    private final KnowledgeBaseIngestionService ingestionService;
    private final AtomicLong lastReingestEpochMs = new AtomicLong(0L);

    public InsightController(AiConciergeService conciergeService,
                             PricingPredictionService pricingService,
                             DelayPredictionService delayService,
                             RecommendationService recommendationService,
                             AnalyticsService analyticsService,
                             AiChatService aiChatService,
                             KnowledgeBaseIngestionService ingestionService) {
        this.conciergeService = conciergeService;
        this.pricingService = pricingService;
        this.delayService = delayService;
        this.recommendationService = recommendationService;
        this.analyticsService = analyticsService;
        this.aiChatService = aiChatService;
        this.ingestionService = ingestionService;
    }

    /**
     * Public availability probe. Intentionally minimal: it must not disclose provider names,
     * model identifiers or internal pipeline state. Full detail lives in
     * {@link #getProviderDiagnostics(String, String)} behind role protection.
     */
    @GetMapping("/providers/status")
    public ResponseEntity<ApiResponse<AiAvailabilityDto>> getProviderStatus(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AiAvailabilityDto availability = aiChatService.getAvailability();
        return ResponseEntity.ok(ApiResponse.success(availability, "AI availability retrieved successfully", correlationId));
    }

    /**
     * Operator-only diagnostics: provider names, model identifiers and pipeline configuration.
     * Authorization is enforced by {@code SecurityAuthorizationAspect} via {@link RequireRoles}.
     */
    @GetMapping("/providers/diagnostics")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<AiProviderStatusDto>> getProviderDiagnostics(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AiProviderStatusDto status = aiChatService.getProviderStatus();
        return ResponseEntity.ok(ApiResponse.success(status, "AI LLM Provider status retrieved successfully", correlationId));
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<ChatResponse>> chat(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @Valid @RequestBody ChatRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        ChatResponse response = conciergeService.chat(effectiveUserId, request);
        return ResponseEntity.ok(ApiResponse.success(response, "AI Concierge response generated successfully", correlationId));
    }

    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<List<ChatConversation>>> getUserConversations(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        List<ChatConversation> conversations = conciergeService.getUserConversations(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(conversations, "User conversations retrieved successfully", correlationId));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> getConversationMessages(
            @PathVariable String conversationId,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        List<ChatMessage> messages = conciergeService.getConversationMessages(conversationId, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(messages, "Conversation messages retrieved successfully", correlationId));
    }

    @DeleteMapping("/conversations/{conversationId}")
    public ResponseEntity<ApiResponse<Void>> deleteConversation(
            @PathVariable String conversationId,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        conciergeService.deleteConversation(conversationId, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(null, "Conversation deleted successfully", correlationId));
    }

    @DeleteMapping("/conversations")
    public ResponseEntity<ApiResponse<Void>> deleteAllConversations(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        conciergeService.deleteAllConversations(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(null, "All conversations deleted successfully", correlationId));
    }

    @GetMapping("/recommendations")
    public ResponseEntity<ApiResponse<List<RecommendationDto>>> getRecommendations(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        List<RecommendationDto> recommendations = recommendationService.getRecommendationsForUser(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(recommendations, "Recommendations retrieved successfully", correlationId));
    }

    @PostMapping("/recommendations/generate")
    public ResponseEntity<ApiResponse<List<RecommendationDto>>> generateRecommendations(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestParam(required = false, defaultValue = "NDLS") String origin,
            @RequestParam(required = false, defaultValue = "MMCT") String destination,
            @RequestParam(required = false, defaultValue = "3A") String travelClass,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        List<RecommendationDto> recommendations = recommendationService.generateRecommendationsForUser(effectiveUserId, origin, destination, travelClass);
        return ResponseEntity.ok(ApiResponse.success(recommendations, "Real-time AI recommendations generated successfully", correlationId));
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
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
    public ResponseEntity<ApiResponse<AnalyticsDashboardDto>> getAnalyticsDashboard(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AnalyticsDashboardDto dashboard = analyticsService.getAnalyticsDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard, "Analytics dashboard retrieved successfully", correlationId));
    }

    @GetMapping("/analytics/insights")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
    public ResponseEntity<ApiResponse<AiOperationalInsightDto>> getAiOperationalInsights(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AiOperationalInsightDto insights = analyticsService.getAiOperationalInsights();
        return ResponseEntity.ok(ApiResponse.success(insights, "AI Operational insights generated successfully", correlationId));
    }

    @PostMapping("/rag/reingest")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_SYSTEM})
    public ResponseEntity<ApiResponse<Map<String, Object>>> reingestKnowledgeBase(
            @RequestParam(required = false, defaultValue = "true") boolean force,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String actor = (userId != null && !userId.isBlank()) ? userId : UserContext.getUserId();
        long now = System.currentTimeMillis();
        long prev = lastReingestEpochMs.get();
        if ((prev > 0 && (now - prev) < RAG_REINGEST_COOLDOWN_MS)
                || !lastReingestEpochMs.compareAndSet(prev, now)) {
            log.warn("AUDIT rag_reingest_rate_limited actor={} forced={} correlationId={}", actor, force, correlationId);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Knowledge base re-ingestion is rate-limited; retry after cooldown.");
        }

        int ingestedCount = ingestionService.ingestKnowledgeBase(force);
        log.info("AUDIT rag_reingest actor={} forced={} ingestedDocuments={} correlationId={}",
                actor, force, ingestedCount, correlationId);
        Map<String, Object> payload = Map.of(
                "ingestedDocuments", ingestedCount,
                "forced", force,
                "status", ingestedCount > 0 ? "SUCCESS" : "SKIPPED_OR_UP_TO_DATE"
        );
        return ResponseEntity.ok(ApiResponse.success(payload, "Knowledge base re-ingestion processed successfully", correlationId));
    }
}
