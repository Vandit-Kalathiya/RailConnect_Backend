package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "seat_holds")
@Getter
@Setter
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
}
