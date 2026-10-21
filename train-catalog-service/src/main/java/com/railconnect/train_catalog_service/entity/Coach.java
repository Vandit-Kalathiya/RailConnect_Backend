package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "coaches")
@Getter
@Setter
public class Coach {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "train_id", nullable = false)
    private Train train;

    @Column(name = "coach_number", length = 10, nullable = false)
    private String coachNumber;

    @Column(name = "travel_class", length = 20, nullable = false)
    private String travelClass;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    public Coach() {
        this.id = UUID.randomUUID().toString();
    }

    public Coach(String id, Train train, String coachNumber, String travelClass, int totalSeats) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.train = train;
        this.coachNumber = coachNumber;
        this.travelClass = travelClass;
        this.totalSeats = totalSeats;
    }
}
