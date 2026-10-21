package com.railconnect.feedback_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reviews")
@Getter
@Setter
public class Review {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "booking_id", length = 36)
    private String bookingId;

    @Column(name = "train_id", length = 36, nullable = false)
    private String trainId;

    @Column(name = "overall_rating", nullable = false)
    private int overallRating;

    @Column(name = "punctuality_rating")
    private Integer punctualityRating;

    @Column(name = "cleanliness_rating")
    private Integer cleanlinessRating;

    @Column(name = "food_rating")
    private Integer foodRating;

    @Column(name = "staff_rating")
    private Integer staffRating;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Column(name = "sentiment", length = 20)
    private String sentiment; // "POSITIVE", "NEUTRAL", "NEGATIVE"

    @Column(name = "moderation_status", length = 30)
    private String moderationStatus = "APPROVED"; // "PENDING", "APPROVED", "REJECTED"

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Review() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public Review(String id, String userId, String bookingId, String trainId, int overallRating, Integer punctualityRating, Integer cleanlinessRating, Integer foodRating, Integer staffRating, String title, String comment, String sentiment, String moderationStatus) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.userId = userId;
        this.bookingId = bookingId;
        this.trainId = trainId;
        this.overallRating = overallRating;
        this.punctualityRating = punctualityRating;
        this.cleanlinessRating = cleanlinessRating;
        this.foodRating = foodRating;
        this.staffRating = staffRating;
        this.title = title;
        this.comment = comment;
        this.sentiment = sentiment;
        this.moderationStatus = moderationStatus != null ? moderationStatus : "APPROVED";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }
}
