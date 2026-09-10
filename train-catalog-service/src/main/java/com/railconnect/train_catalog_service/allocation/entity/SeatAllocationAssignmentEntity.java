package com.railconnect.train_catalog_service.allocation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "seat_allocation_assignments")
public class SeatAllocationAssignmentEntity {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id", nullable = false)
    private SeatAllocationEntity allocation;

    @Column(name = "passenger_id", nullable = false)
    private String passengerId;

    @Column(name = "seat_id")
    private String seatId;

    @Column(name = "coach_number")
    private String coachNumber;

    @Column(name = "seat_number")
    private int seatNumber;

    @Column(name = "berth_type")
    private String berthType;

    @Column(name = "from_segment_index", nullable = false)
    private int fromSegmentIndex;

    @Column(name = "to_segment_index_exclusive", nullable = false)
    private int toSegmentIndexExclusive;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "queue_position")
    private int queuePosition;

    public SeatAllocationAssignmentEntity() {}

    public SeatAllocationAssignmentEntity(
        String id, SeatAllocationEntity allocation, String passengerId, String seatId,
        String coachNumber, int seatNumber, String berthType, int fromSegmentIndex,
        int toSegmentIndexExclusive, String status, int queuePosition
    ) {
        this.id = id;
        this.allocation = allocation;
        this.passengerId = passengerId;
        this.seatId = seatId;
        this.coachNumber = coachNumber;
        this.seatNumber = seatNumber;
        this.berthType = berthType;
        this.fromSegmentIndex = fromSegmentIndex;
        this.toSegmentIndexExclusive = toSegmentIndexExclusive;
        this.status = status;
        this.queuePosition = queuePosition;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public SeatAllocationEntity getAllocation() {
        return allocation;
    }

    public void setAllocation(SeatAllocationEntity allocation) {
        this.allocation = allocation;
    }

    public String getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(String passengerId) {
        this.passengerId = passengerId;
    }

    public String getSeatId() {
        return seatId;
    }

    public void setSeatId(String seatId) {
        this.seatId = seatId;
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

    public int getFromSegmentIndex() {
        return fromSegmentIndex;
    }

    public void setFromSegmentIndex(int fromSegmentIndex) {
        this.fromSegmentIndex = fromSegmentIndex;
    }

    public int getToSegmentIndexExclusive() {
        return toSegmentIndexExclusive;
    }

    public void setToSegmentIndexExclusive(int toSegmentIndexExclusive) {
        this.toSegmentIndexExclusive = toSegmentIndexExclusive;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getQueuePosition() {
        return queuePosition;
    }

    public void setQueuePosition(int queuePosition) {
        this.queuePosition = queuePosition;
    }
}
