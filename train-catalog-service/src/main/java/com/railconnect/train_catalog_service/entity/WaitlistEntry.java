package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "waitlist_entries")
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

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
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

    public String getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(String passengerId) {
        this.passengerId = passengerId;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public String getEntryType() {
        return entryType;
    }

    public void setEntryType(String entryType) {
        this.entryType = entryType;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
