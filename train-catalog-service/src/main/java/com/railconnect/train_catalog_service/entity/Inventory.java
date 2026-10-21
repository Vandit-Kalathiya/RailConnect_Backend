package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "inventories")
@Getter
@Setter
public class Inventory {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "train_id", nullable = false)
    private Train train;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", length = 20, nullable = false)
    private String travelClass;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Column(name = "rac_seats", nullable = false)
    private int racSeats;

    @Column(name = "rac_available", nullable = false)
    private int racAvailable;

    @Column(name = "waitlist_seats", nullable = false)
    private int waitlistSeats;

    @Column(name = "waitlist_available", nullable = false)
    private int waitlistAvailable;

    @Version
    @Column(name = "version")
    private Long version;

    public Inventory() {
        this.id = UUID.randomUUID().toString();
    }

    public Inventory(String id, Train train, LocalDate travelDate, String travelClass, int totalSeats, int racSeats, int waitlistSeats) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.train = train;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.totalSeats = totalSeats;
        this.availableSeats = totalSeats;
        this.racSeats = racSeats;
        this.racAvailable = racSeats;
        this.waitlistSeats = waitlistSeats;
        this.waitlistAvailable = waitlistSeats;
    }
}
