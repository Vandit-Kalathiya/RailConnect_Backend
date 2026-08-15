package com.railconnect.feedback_service.service;

import com.railconnect.feedback_service.dto.ReviewDto;
import com.railconnect.feedback_service.dto.SubmitReviewRequest;
import com.railconnect.feedback_service.dto.TrainRatingSummaryDto;
import com.railconnect.feedback_service.entity.Review;
import com.railconnect.feedback_service.event.FeedbackEventPublisher;
import com.railconnect.feedback_service.repository.ReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedbackServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private FeedbackEventPublisher eventPublisher;

    @InjectMocks
    private FeedbackServiceImpl feedbackService;

    private Review sampleReview;

    @BeforeEach
    void setUp() {
        sampleReview = new Review(
                "rev-1", "user-1", "booking-1", "train-1", 5, 5, 4, 4, 5,
                "Great journey", "Clean coach and on time", "POSITIVE", "APPROVED"
        );
    }

    @Test
    void testSubmitReviewSuccess() {
        SubmitReviewRequest request = new SubmitReviewRequest(
                "booking-1", "train-1", 5, 5, 4, 4, 5,
                "Great journey", "Clean coach and on time"
        );

        when(reviewRepository.save(any(Review.class))).thenReturn(sampleReview);

        ReviewDto dto = feedbackService.submitReview("user-1", request);

        assertNotNull(dto);
        assertEquals("train-1", dto.getTrainId());
        assertEquals(5, dto.getOverallRating());
        verify(eventPublisher, times(1)).publishFeedbackSubmitted(eq("rev-1"), any());
    }

    @Test
    void testGetTrainRatingSummary() {
        when(reviewRepository.findByTrainIdAndModerationStatus("train-1", "APPROVED"))
                .thenReturn(Collections.singletonList(sampleReview));

        TrainRatingSummaryDto summary = feedbackService.getTrainRatingSummary("train-1");

        assertNotNull(summary);
        assertEquals(5.0, summary.getAverageOverallRating());
        assertEquals(1, summary.getTotalReviews());
    }
}
