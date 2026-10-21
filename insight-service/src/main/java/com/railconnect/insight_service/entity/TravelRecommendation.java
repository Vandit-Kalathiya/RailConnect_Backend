package com.railconnect.insight_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "travel_recommendations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TravelRecommendation {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "train_id", length = 36, nullable = false)
    private String trainId;

    @Column(name = "train_number", length = 10, nullable = false)
    private String trainNumber;

    @Column(name = "train_name", length = 255, nullable = false)
    private String trainName;

    @Column(name = "origin", length = 10, nullable = false)
    private String origin;

    @Column(name = "destination", length = 10, nullable = false)
    private String destination;

    @Column(name = "match_score", nullable = false)
    private double matchScore;

    @Column(name = "reason", length = 255, nullable = false)
    private String reason;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    public TravelRecommendation(String id, String userId, String trainId, String trainNumber, String trainName, String origin, String destination, double matchScore, String reason) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.userId = userId;
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.origin = origin;
        this.destination = destination;
        this.matchScore = matchScore;
        this.reason = reason;
        this.createdAt = Instant.now();
    }
}
