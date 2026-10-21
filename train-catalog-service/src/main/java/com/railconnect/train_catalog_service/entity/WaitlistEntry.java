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
@Table(name = "waitlist_entries")
@Getter
@Setter
public class WaitlistEntry {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "pnr", length = 20, nullable = false)
    private String pnr;

    @Column(name = "train_id", length = 36, nullable = false)
    private String trainId;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", length = 20, nullable = false)
    private String travelClass;

    @Column(name = "passenger_id", length = 36, nullable = false)
    private String passengerId;

    @Column(name = "passenger_name", length = 255, nullable = false)
    private String passengerName;

    @Column(name = "entry_type", length = 20, nullable = false)
    private String entryType; // "RAC" or "WAITLIST"

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "status", length = 30, nullable = false)
    private String status; // "PENDING", "PROMOTED", "CANCELLED"

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public WaitlistEntry() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public WaitlistEntry(String id, String pnr, String trainId, LocalDate travelDate, String travelClass, String passengerId, String passengerName, String entryType, int position, String status) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.pnr = pnr;
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.passengerId = passengerId;
        this.passengerName = passengerName;
        this.entryType = entryType;
        this.position = position;
        this.status = status;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }
}
