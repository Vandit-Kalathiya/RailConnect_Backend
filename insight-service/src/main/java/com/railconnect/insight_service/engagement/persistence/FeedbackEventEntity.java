package com.railconnect.insight_service.engagement.persistence;

import com.railconnect.insight_service.engagement.feedback.FeedbackType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/** Impression/click/conversion/dismissal, always tied back to the recommendation that caused it (09). */
@Entity
@Table(name = "feedback_events", uniqueConstraints = @UniqueConstraint(columnNames = {"recommendation_id", "type"}))
public class FeedbackEventEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "recommendation_id", length = 36, nullable = false)
    private String recommendationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private FeedbackType type;

    @Column(name = "conversion_type", length = 60)
    private String conversionType;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected FeedbackEventEntity() {
    }

    public FeedbackEventEntity(String recommendationId, FeedbackType type, String conversionType, Instant occurredAt) {
        this.id = UUID.randomUUID().toString();
        this.recommendationId = recommendationId;
        this.type = type;
        this.conversionType = conversionType;
        this.occurredAt = occurredAt;
    }

    public String getId() {
        return id;
    }

    public String getRecommendationId() {
        return recommendationId;
    }

    public FeedbackType getType() {
        return type;
    }

    public String getConversionType() {
        return conversionType;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
