package com.railconnect.feedback_service.event;

public interface FeedbackEventPublisher {
    void publishFeedbackSubmitted(String reviewId, Object payload);
    void publishFeedbackModerated(String reviewId, Object payload);
}
