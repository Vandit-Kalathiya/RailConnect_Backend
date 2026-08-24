package com.railconnect.insight_service.engagement.persistence;

import com.railconnect.insight_service.engagement.delivery.Channel;
import com.railconnect.insight_service.engagement.delivery.SuppressionReason;
import com.railconnect.insight_service.engagement.recommendation.RecommendationStatus;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Durable, scored recommendation (10) - the only intermediate computation stage that gets persisted; see {@code RecommendationCandidate}. */
@Entity
@Table(name = "recommendations")
public class RecommendationEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "trigger_firing_id", length = 36, nullable = false)
    private String triggerFiringId;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "candidate_type", length = 60, nullable = false)
    private String candidateType;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body", nullable = false)
    private String body;

    @Column(name = "score", nullable = false)
    private double score;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "score_breakdown", nullable = false)
    private Map<String, Double> scoreBreakdown;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private TriggerType category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RecommendationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "suppression_reason", length = 40)
    private SuppressionReason suppressionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel_used", length = 20)
    private Channel channelUsed;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RecommendationEntity() {
    }

    public RecommendationEntity(String triggerFiringId, String userId, String candidateType, String title, String body,
                                 double score, Map<String, Double> scoreBreakdown, TriggerType category, Instant createdAt) {
        this.id = UUID.randomUUID().toString();
        this.triggerFiringId = triggerFiringId;
        this.userId = userId;
        this.candidateType = candidateType;
        this.title = title;
        this.body = body;
        this.score = score;
        this.scoreBreakdown = scoreBreakdown;
        this.category = category;
        this.status = RecommendationStatus.SUPPRESSED;
        this.createdAt = createdAt;
    }

    public void approve(Channel channel) {
        this.status = RecommendationStatus.APPROVED;
        this.channelUsed = channel;
        this.suppressionReason = null;
    }

    public void suppress(SuppressionReason reason) {
        this.status = RecommendationStatus.SUPPRESSED;
        this.suppressionReason = reason;
        this.channelUsed = null;
    }

    public String getId() {
        return id;
    }

    public String getTriggerFiringId() {
        return triggerFiringId;
    }

    public String getUserId() {
        return userId;
    }

    public String getCandidateType() {
        return candidateType;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public double getScore() {
        return score;
    }

    public Map<String, Double> getScoreBreakdown() {
        return scoreBreakdown;
    }

    public TriggerType getCategory() {
        return category;
    }

    public RecommendationStatus getStatus() {
        return status;
    }

    public SuppressionReason getSuppressionReason() {
        return suppressionReason;
    }

    public Channel getChannelUsed() {
        return channelUsed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
