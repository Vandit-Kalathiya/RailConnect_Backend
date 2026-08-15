package com.railconnect.feedback_service.dto;

import java.time.Instant;

public class ReviewDto {
    private String id;
    private String userId;
    private String bookingId;
    private String trainId;
    private int overallRating;
    private Integer punctualityRating;
    private Integer cleanlinessRating;
    private Integer foodRating;
    private Integer staffRating;
    private String title;
    private String comment;
    private String sentiment;
    private String moderationStatus;
    private Instant createdAt;

    public ReviewDto() {}

    public ReviewDto(String id, String userId, String bookingId, String trainId, int overallRating, Integer punctualityRating, Integer cleanlinessRating, Integer foodRating, Integer staffRating, String title, String comment, String sentiment, String moderationStatus, Instant createdAt) {
        this.id = id;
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
        this.moderationStatus = moderationStatus;
        this.createdAt = createdAt;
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

    public String getBookingId() {
        return bookingId;
    }

    public void setBookingId(String bookingId) {
        this.bookingId = bookingId;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public int getOverallRating() {
        return overallRating;
    }

    public void setOverallRating(int overallRating) {
        this.overallRating = overallRating;
    }

    public Integer getPunctualityRating() {
        return punctualityRating;
    }

    public void setPunctualityRating(Integer punctualityRating) {
        this.punctualityRating = punctualityRating;
    }

    public Integer getCleanlinessRating() {
        return cleanlinessRating;
    }

    public void setCleanlinessRating(Integer cleanlinessRating) {
        this.cleanlinessRating = cleanlinessRating;
    }

    public Integer getFoodRating() {
        return foodRating;
    }

    public void setFoodRating(Integer foodRating) {
        this.foodRating = foodRating;
    }

    public Integer getStaffRating() {
        return staffRating;
    }

    public void setStaffRating(Integer staffRating) {
        this.staffRating = staffRating;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getSentiment() {
        return sentiment;
    }

    public void setSentiment(String sentiment) {
        this.sentiment = sentiment;
    }

    public String getModerationStatus() {
        return moderationStatus;
    }

    public void setModerationStatus(String moderationStatus) {
        this.moderationStatus = moderationStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
