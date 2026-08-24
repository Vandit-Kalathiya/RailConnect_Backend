package com.railconnect.insight_service.engagement.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Minimal, deliberate addition beyond the documented persisted-entity list (10) - required to
 * make {@code PostJourneyReviewTrigger} genuinely event/time-driven rather than faked: tracks
 * confirmed bookings so a scheduled sweep can detect "journey date + delay elapsed, no review
 * yet" without inventing a signal the platform doesn't otherwise provide.
 */
@Entity
@Table(name = "tracked_bookings")
public class TrackedBookingEntity {

    @Id
    @Column(name = "booking_reference", length = 64, nullable = false)
    private String bookingReference;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "train_number", length = 10, nullable = false)
    private String trainNumber;

    @Column(name = "travel_date")
    private LocalDate travelDate;

    @Column(name = "confirmed_at", nullable = false)
    private Instant confirmedAt;

    @Column(name = "reviewed", nullable = false)
    private boolean reviewed;

    @Column(name = "review_nudge_sent", nullable = false)
    private boolean reviewNudgeSent;

    protected TrackedBookingEntity() {
    }

    public TrackedBookingEntity(String bookingReference, String userId, String trainNumber, LocalDate travelDate, Instant confirmedAt) {
        this.bookingReference = bookingReference;
        this.userId = userId;
        this.trainNumber = trainNumber;
        this.travelDate = travelDate;
        this.confirmedAt = confirmedAt;
        this.reviewed = false;
        this.reviewNudgeSent = false;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public String getUserId() {
        return userId;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public LocalDate getTravelDate() {
        return travelDate;
    }

    public boolean isReviewed() {
        return reviewed;
    }

    public void markReviewed() {
        this.reviewed = true;
    }

    public boolean isReviewNudgeSent() {
        return reviewNudgeSent;
    }

    public void markReviewNudgeSent() {
        this.reviewNudgeSent = true;
    }
}
