package com.railconnect.feedback_service.service;

import com.railconnect.feedback_service.dto.ReviewDto;
import com.railconnect.feedback_service.dto.SubmitReviewRequest;
import com.railconnect.feedback_service.dto.TrainRatingSummaryDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface FeedbackService {
    ReviewDto submitReview(String userId, SubmitReviewRequest request);
    Page<ReviewDto> getReviewsByTrain(String trainId, Pageable pageable);
    TrainRatingSummaryDto getTrainRatingSummary(String trainId);
    Page<ReviewDto> getUserReviews(String userId, Pageable pageable);
    ReviewDto moderateReview(String reviewId, String status);
}
