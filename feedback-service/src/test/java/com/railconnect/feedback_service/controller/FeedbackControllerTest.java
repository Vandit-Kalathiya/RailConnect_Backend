package com.railconnect.feedback_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.feedback_service.dto.ReviewDto;
import com.railconnect.feedback_service.dto.SubmitReviewRequest;
import com.railconnect.feedback_service.dto.TrainRatingSummaryDto;
import com.railconnect.feedback_service.service.FeedbackService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class FeedbackControllerTest {

    private MockMvc mockMvc;

    @Mock
    private FeedbackService feedbackService;

    @InjectMocks
    private FeedbackController feedbackController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(feedbackController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void testSubmitReview() throws Exception {
        SubmitReviewRequest request = new SubmitReviewRequest(
                "booking-1", "train-1", 5, 5, 4, 4, 5,
                "Great journey", "Clean coach and on time"
        );
        ReviewDto response = new ReviewDto(
                "rev-1", "user-1", "booking-1", "train-1", 5, 5, 4, 4, 5,
                "Great journey", "Clean coach and on time", "POSITIVE", "APPROVED", Instant.now()
        );

        when(feedbackService.submitReview(eq("user-1"), any(SubmitReviewRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/feedback")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.overallRating").value(5))
                .andExpect(jsonPath("$.data.sentiment").value("POSITIVE"));
    }

    @Test
    void testGetTrainRatingSummary() throws Exception {
        TrainRatingSummaryDto summary = new TrainRatingSummaryDto("train-1", 4.5, 4.8, 4.2, 4.0, 4.5, 120);

        when(feedbackService.getTrainRatingSummary("train-1")).thenReturn(summary);

        mockMvc.perform(get("/api/v1/feedback/train/train-1/ratings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.averageOverallRating").value(4.5))
                .andExpect(jsonPath("$.data.totalReviews").value(120));
    }
}
