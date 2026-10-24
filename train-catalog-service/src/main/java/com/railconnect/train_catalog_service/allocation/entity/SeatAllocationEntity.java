package com.railconnect.train_catalog_service.allocation.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "seat_allocations")
public class SeatAllocationEntity {

    @Id
    private String id;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(name = "train_operation_id", nullable = false)
    private String trainOperationId;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", nullable = false)
    private String travelClass;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "quality", nullable = false)
    private String quality;

    @Column(name = "idempotency_key", unique = true)
    private String idempotencyKey;

    @Column(name = "snapshot_version", nullable = false)
    private long snapshotVersion;

    @Column(name = "strategy_used", nullable = false)
    private String strategyUsed;

    /**
     * Legacy hold handle. Seats are no longer held, so this is left null for new allocations.
     * The column is retained for historical rows and for the booking-service contract.
     */
    @Column(name = "hold_reference")
    private String holdReference;

    /**
     * Legacy hold deadline. Null for every allocation created after holds were retired; nothing
     * expires a seat any more.
     */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "allocation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SeatAllocationAssignmentEntity> assignments = new ArrayList<>();

    @OneToMany(mappedBy = "allocation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SeatAllocationDecisionEntity> decisions = new ArrayList<>();

    public SeatAllocationEntity() {}

    public SeatAllocationEntity(
        String id, String requestId, String trainOperationId, LocalDate travelDate,
        String travelClass, String status, String quality, String idempotencyKey,
        long snapshotVersion, String strategyUsed, String holdReference,
        Instant expiresAt, Instant createdAt, Instant updatedAt
    ) {
        this.id = id;
        this.requestId = requestId;
        this.trainOperationId = trainOperationId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.status = status;
        this.quality = quality;
        this.idempotencyKey = idempotencyKey;
        this.snapshotVersion = snapshotVersion;
        this.strategyUsed = strategyUsed;
        this.holdReference = holdReference;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getQuality() {
        return quality;
    }

    public void setQuality(String quality) {
        this.quality = quality;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public long getSnapshotVersion() {
        return snapshotVersion;
    }

    public void setSnapshotVersion(long snapshotVersion) {
        this.snapshotVersion = snapshotVersion;
    }

    public String getStrategyUsed() {
        return strategyUsed;
    }

    public void setStrategyUsed(String strategyUsed) {
        this.strategyUsed = strategyUsed;
    }

    public String getHoldReference() {
        return holdReference;
    }

    public void setHoldReference(String holdReference) {
        this.holdReference = holdReference;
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

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<SeatAllocationAssignmentEntity> getAssignments() {
        return assignments;
    }

    public void setAssignments(List<SeatAllocationAssignmentEntity> assignments) {
        this.assignments = assignments;
    }

    public List<SeatAllocationDecisionEntity> getDecisions() {
        return decisions;
    }

    public void setDecisions(List<SeatAllocationDecisionEntity> decisions) {
        this.decisions = decisions;
    }
}
