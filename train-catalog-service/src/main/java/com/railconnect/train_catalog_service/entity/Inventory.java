package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "inventories")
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

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Train getTrain() {
        return train;
    }

    public void setTrain(Train train) {
        this.train = train;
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

    public int getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(int totalSeats) {
        this.totalSeats = totalSeats;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public void setAvailableSeats(int availableSeats) {
        this.availableSeats = availableSeats;
    }

    public int getRacSeats() {
        return racSeats;
    }

    public void setRacSeats(int racSeats) {
        this.racSeats = racSeats;
    }

    public int getRacAvailable() {
        return racAvailable;
    }

    public void setRacAvailable(int racAvailable) {
        this.racAvailable = racAvailable;
    }

    public int getWaitlistSeats() {
        return waitlistSeats;
    }

    public void setWaitlistSeats(int waitlistSeats) {
        this.waitlistSeats = waitlistSeats;
    }

    public int getWaitlistAvailable() {
        return waitlistAvailable;
    }

    public void setWaitlistAvailable(int waitlistAvailable) {
        this.waitlistAvailable = waitlistAvailable;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
