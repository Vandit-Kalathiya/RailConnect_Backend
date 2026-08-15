package com.railconnect.insight_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "travel_recommendations")
public class TravelRecommendation {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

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
    private Instant createdAt;

    public TravelRecommendation() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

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

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getTrainName() {
        return trainName;
    }

    public void setTrainName(String trainName) {
        this.trainName = trainName;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public double getMatchScore() {
        return matchScore;
    }

    public void setMatchScore(double matchScore) {
        this.matchScore = matchScore;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
