package com.railconnect.train_catalog_service.allocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "seat_segment_occupancies", uniqueConstraints = {
    @UniqueConstraint(name = "uq_seat_op_coach_seat", columnNames = {"train_operation_id", "coach_number", "seat_number"})
})
public class SeatSegmentOccupancyEntity {

    @Id
    private String id;

    @Column(name = "train_id", nullable = false)
    private String trainId;

    @Column(name = "train_operation_id", nullable = false)
    private String trainOperationId;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", nullable = false)
    private String travelClass;

    @Column(name = "coach_id", nullable = false)
    private String coachId;

    @Column(name = "coach_number", nullable = false)
    private String coachNumber;

    @Column(name = "seat_number", nullable = false)
    private int seatNumber;

    @Column(name = "berth_type", nullable = false)
    private String berthType;

    @Column(name = "seat_position", nullable = false)
    private String seatPosition;

    @Column(name = "is_accessible")
    private boolean isAccessible;

    @Column(name = "is_near_lavatory")
    private boolean isNearLavatory;

    @Column(name = "deck")
    private String deck = "SINGLE";

    @Column(name = "occupied_segments_bitmap", nullable = false)
    private byte[] occupiedSegmentsBitmap;

    @Version
    @Column(name = "version")
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SeatSegmentOccupancyEntity() {}

    public SeatSegmentOccupancyEntity(
        String id, String trainId, String trainOperationId, LocalDate travelDate,
        String travelClass, String coachId, String coachNumber, int seatNumber,
        String berthType, String seatPosition, boolean isAccessible, boolean isNearLavatory,
        String deck, byte[] occupiedSegmentsBitmap, Instant createdAt, Instant updatedAt
    ) {
        this.id = id;
        this.trainId = trainId;
        this.trainOperationId = trainOperationId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.coachId = coachId;
        this.coachNumber = coachNumber;
        this.seatNumber = seatNumber;
        this.berthType = berthType;
        this.seatPosition = seatPosition;
        this.isAccessible = isAccessible;
        this.isNearLavatory = isNearLavatory;
        this.deck = deck != null ? deck : "SINGLE";
        this.occupiedSegmentsBitmap = occupiedSegmentsBitmap;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public String getTrainOperationId() {
        return trainOperationId;
    }

    public void setTrainOperationId(String trainOperationId) {
        this.trainOperationId = trainOperationId;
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

    public String getCoachId() {
        return coachId;
    }

    public void setCoachId(String coachId) {
        this.coachId = coachId;
    }

    public String getCoachNumber() {
        return coachNumber;
    }

    public void setCoachNumber(String coachNumber) {
        this.coachNumber = coachNumber;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(int seatNumber) {
        this.seatNumber = seatNumber;
    }

    public String getBerthType() {
        return berthType;
    }

    public void setBerthType(String berthType) {
        this.berthType = berthType;
    }

    public String getSeatPosition() {
        return seatPosition;
    }

    public void setSeatPosition(String seatPosition) {
        this.seatPosition = seatPosition;
    }

    public boolean isAccessible() {
        return isAccessible;
    }

    public void setAccessible(boolean accessible) {
        isAccessible = accessible;
    }

    public boolean isNearLavatory() {
        return isNearLavatory;
    }

    public void setNearLavatory(boolean nearLavatory) {
        isNearLavatory = nearLavatory;
    }

    public String getDeck() {
        return deck;
    }

    public void setDeck(String deck) {
        this.deck = deck;
    }

    public byte[] getOccupiedSegmentsBitmap() {
        return occupiedSegmentsBitmap;
    }

    public void setOccupiedSegmentsBitmap(byte[] occupiedSegmentsBitmap) {
        this.occupiedSegmentsBitmap = occupiedSegmentsBitmap;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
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
