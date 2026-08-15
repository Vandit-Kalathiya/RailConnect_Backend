package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "seat_holds")
public class SeatHold {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "hold_reference", length = 50, nullable = false, unique = true)
    private String holdReference;

    @Column(name = "train_id", length = 36, nullable = false)
    private String trainId;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", length = 20, nullable = false)
    private String travelClass;

    @Column(name = "seat_numbers", columnDefinition = "TEXT", nullable = false)
    private String seatNumbers;

    @Column(name = "held_seats_count", nullable = false)
    private int heldSeatsCount;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "status", length = 30, nullable = false)
    private String status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public SeatHold() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public SeatHold(String id, String holdReference, String trainId, LocalDate travelDate, String travelClass, String seatNumbers, int heldSeatsCount, String userId, String status, Instant expiresAt) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.holdReference = holdReference;
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.seatNumbers = seatNumbers;
        this.heldSeatsCount = heldSeatsCount;
        this.userId = userId;
        this.status = status;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getHoldReference() {
        return holdReference;
    }

    public void setHoldReference(String holdReference) {
        this.holdReference = holdReference;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public LocalDate getTravelDate() {
        return travelDate;
    }

    public void setTravelDate(LocalDate travelDate) {
        this.travelDate = travelDate;
    }

    public String getTravelClass() {
        return travelClass;
    }

    public void setTravelClass(String travelClass) {
        this.travelClass = travelClass;
    }

    public String getSeatNumbers() {
        return seatNumbers;
    }

    public void setSeatNumbers(String seatNumbers) {
        this.seatNumbers = seatNumbers;
    }

    public int getHeldSeatsCount() {
        return heldSeatsCount;
    }

    public void setHeldSeatsCount(int heldSeatsCount) {
        this.heldSeatsCount = heldSeatsCount;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
