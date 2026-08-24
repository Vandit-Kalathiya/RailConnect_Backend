package com.railconnect.insight_service.engagement.api;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.common.dto.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The documented REST surface for the engagement module (11) - mostly internal/Kafka-driven;
 * this is only the in-app recommendation feed and feedback capture. Nothing here can directly
 * "fire" a recommendation, bypassing trigger detection and ranking (11 §internal).
 */
@RestController
@RequestMapping("/api/v1/recommendations")
public class EngagementController {

    private final EngagementFeedService feedService;

    public EngagementController(EngagementFeedService feedService) {
        this.feedService = feedService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<PageResponse<RecommendationCardDto>>> getMyRecommendations(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        Page<RecommendationCardDto> result = feedService.feedFor(effectiveUserId, page, size);
        PageResponse<RecommendationCardDto> response = PageResponse.of(result.getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages(), result.isFirst(), result.isLast());
        return ResponseEntity.ok(ApiResponse.success(response, "Recommendations retrieved successfully", correlationId));
    }

    @PostMapping("/{id}/impression")
    public ResponseEntity<ApiResponse<Void>> recordImpression(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        feedService.recordImpression(id, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(null, "Impression recorded", correlationId));
    }

    @PostMapping("/{id}/click")
    public ResponseEntity<ApiResponse<Void>> recordClick(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        feedService.recordClick(id, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(null, "Click recorded", correlationId));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<ApiResponse<Void>> recordDismiss(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        feedService.recordDismissal(id, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(null, "Dismissal recorded", correlationId));
    }

    @GetMapping("/{id}/explanation")
    public ResponseEntity<ApiResponse<RecommendationExplanationDto>> getExplanation(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        RecommendationExplanationDto explanation = feedService.explanationFor(id, effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(explanation, "Explanation retrieved successfully", correlationId));
    }
}
