package com.railconnect.feedback_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.common.dto.PageResponse;
import com.railconnect.feedback_service.dto.ReviewDto;
import com.railconnect.feedback_service.dto.SubmitReviewRequest;
import com.railconnect.feedback_service.dto.TrainRatingSummaryDto;
import com.railconnect.feedback_service.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ReviewDto>> submitReview(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @Valid @RequestBody SubmitReviewRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        ReviewDto dto = feedbackService.submitReview(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Review submitted successfully", correlationId));
    }

    @GetMapping("/train/{trainId}")
    public ResponseEntity<ApiResponse<PageResponse<ReviewDto>>> getReviewsByTrain(
            @PathVariable String trainId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        Page<ReviewDto> resultPage = feedbackService.getReviewsByTrain(
                trainId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        PageResponse<ReviewDto> pageResponse = PageResponse.of(
                resultPage.getContent(),
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                resultPage.isFirst(),
                resultPage.isLast()
        );
        return ResponseEntity.ok(ApiResponse.success(pageResponse, "Train reviews retrieved successfully", correlationId));
    }

    @GetMapping("/train/{trainId}/ratings")
    public ResponseEntity<ApiResponse<TrainRatingSummaryDto>> getTrainRatingSummary(
            @PathVariable String trainId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        TrainRatingSummaryDto summary = feedbackService.getTrainRatingSummary(trainId);
        return ResponseEntity.ok(ApiResponse.success(summary, "Train rating summary retrieved successfully", correlationId));
    }

    @GetMapping("/user")
    public ResponseEntity<ApiResponse<PageResponse<ReviewDto>>> getUserReviews(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        Page<ReviewDto> resultPage = feedbackService.getUserReviews(
                userId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        PageResponse<ReviewDto> pageResponse = PageResponse.of(
                resultPage.getContent(),
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                resultPage.isFirst(),
                resultPage.isLast()
        );
        return ResponseEntity.ok(ApiResponse.success(pageResponse, "User reviews retrieved successfully", correlationId));
    }

    @PutMapping("/{id}/moderate")
    @com.railconnect.common.annotation.RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_SUPPORT})
    public ResponseEntity<ApiResponse<ReviewDto>> moderateReview(
            @PathVariable String id,
            @RequestBody Map<String, String> payload,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String status = payload.getOrDefault("status", "APPROVED");
        ReviewDto dto = feedbackService.moderateReview(id, status);
        return ResponseEntity.ok(ApiResponse.success(dto, "Review moderated successfully", correlationId));
    }

    private String resolveUserId(String headerUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId;
        }
        if (com.railconnect.common.context.UserContext.isAuthenticated()) {
            return com.railconnect.common.context.UserContext.getUserId();
        }
        throw new com.railconnect.common.exception.UnauthorizedException("User authentication required");
    }
}
