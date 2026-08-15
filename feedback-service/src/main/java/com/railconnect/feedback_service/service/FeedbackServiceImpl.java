package com.railconnect.feedback_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.feedback_service.dto.ReviewDto;
import com.railconnect.feedback_service.dto.SubmitReviewRequest;
import com.railconnect.feedback_service.dto.TrainRatingSummaryDto;
import com.railconnect.feedback_service.entity.Review;
import com.railconnect.feedback_service.event.FeedbackEventPublisher;
import com.railconnect.feedback_service.repository.ReviewRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class FeedbackServiceImpl implements FeedbackService {

    private final ReviewRepository reviewRepository;
    private final FeedbackEventPublisher eventPublisher;

    public FeedbackServiceImpl(ReviewRepository reviewRepository, FeedbackEventPublisher eventPublisher) {
        this.reviewRepository = reviewRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public ReviewDto submitReview(String userId, SubmitReviewRequest request) {
        String sentiment = determineSentiment(request.getOverallRating(), request.getComment());

        Review review = new Review(
                UUID.randomUUID().toString(),
                userId,
                request.getBookingId(),
                request.getTrainId(),
                request.getOverallRating(),
                request.getPunctualityRating(),
                request.getCleanlinessRating(),
                request.getFoodRating(),
                request.getStaffRating(),
                request.getTitle(),
                request.getComment(),
                sentiment,
                "APPROVED"
        );

        Review saved = reviewRepository.save(review);
        ReviewDto dto = mapToDto(saved);

        eventPublisher.publishFeedbackSubmitted(saved.getId(), dto);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewDto> getReviewsByTrain(String trainId, Pageable pageable) {
        return reviewRepository.findByTrainIdAndModerationStatus(trainId, "APPROVED", pageable)
                .map(this::mapToDto);
    }

    @Override
    @Transactional(readOnly = true)
    public TrainRatingSummaryDto getTrainRatingSummary(String trainId) {
        List<Review> reviews = reviewRepository.findByTrainIdAndModerationStatus(trainId, "APPROVED");
        if (reviews.isEmpty()) {
            return new TrainRatingSummaryDto(trainId, 0.0, 0.0, 0.0, 0.0, 0.0, 0);
        }

        double avgOverall = reviews.stream().mapToInt(Review::getOverallRating).average().orElse(0.0);
        double avgPunctuality = reviews.stream().filter(r -> r.getPunctualityRating() != null)
                .mapToInt(Review::getPunctualityRating).average().orElse(0.0);
        double avgCleanliness = reviews.stream().filter(r -> r.getCleanlinessRating() != null)
                .mapToInt(Review::getCleanlinessRating).average().orElse(0.0);
        double avgFood = reviews.stream().filter(r -> r.getFoodRating() != null)
                .mapToInt(Review::getFoodRating).average().orElse(0.0);
        double avgStaff = reviews.stream().filter(r -> r.getStaffRating() != null)
                .mapToInt(Review::getStaffRating).average().orElse(0.0);

        return new TrainRatingSummaryDto(
                trainId,
                roundToOneDecimal(avgOverall),
                roundToOneDecimal(avgPunctuality),
                roundToOneDecimal(avgCleanliness),
                roundToOneDecimal(avgFood),
                roundToOneDecimal(avgStaff),
                reviews.size()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewDto> getUserReviews(String userId, Pageable pageable) {
        return reviewRepository.findByUserId(userId, pageable)
                .map(this::mapToDto);
    }

    @Override
    @Transactional
    public ReviewDto moderateReview(String reviewId, String status) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review", "id", reviewId));

        review.setModerationStatus(status);
        review.setUpdatedAt(Instant.now());
        Review updated = reviewRepository.save(review);

        ReviewDto dto = mapToDto(updated);
        eventPublisher.publishFeedbackModerated(reviewId, dto);
        return dto;
    }

    private String determineSentiment(int rating, String comment) {
        if (rating >= 4) return "POSITIVE";
        if (rating <= 2) return "NEGATIVE";
        return "NEUTRAL";
    }

    private double roundToOneDecimal(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private ReviewDto mapToDto(Review review) {
        return new ReviewDto(
                review.getId(),
                review.getUserId(),
                review.getBookingId(),
                review.getTrainId(),
                review.getOverallRating(),
                review.getPunctualityRating(),
                review.getCleanlinessRating(),
                review.getFoodRating(),
                review.getStaffRating(),
                review.getTitle(),
                review.getComment(),
                review.getSentiment(),
                review.getModerationStatus(),
                review.getCreatedAt()
        );
    }
}
