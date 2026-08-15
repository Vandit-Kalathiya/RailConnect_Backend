package com.railconnect.insight_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "analytics_snapshots")
public class AnalyticsSnapshot {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "snapshot_date", nullable = false, unique = true)
    private LocalDate snapshotDate;

    @Column(name = "total_bookings", nullable = false)
    private int totalBookings;

    @Column(name = "total_revenue", precision = 12, scale = 2, nullable = false)
    private BigDecimal totalRevenue;

    @Column(name = "average_occupancy_rate", nullable = false)
    private double averageOccupancyRate;

    @Column(name = "cancellation_rate", nullable = false)
    private double cancellationRate;

    @Column(name = "top_origin", length = 10)
    private String topOrigin;

    @Column(name = "top_destination", length = 10)
    private String topDestination;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AnalyticsSnapshot() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public AnalyticsSnapshot(String id, LocalDate snapshotDate, int totalBookings, BigDecimal totalRevenue, double averageOccupancyRate, double cancellationRate, String topOrigin, String topDestination) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.snapshotDate = snapshotDate;
        this.totalBookings = totalBookings;
        this.totalRevenue = totalRevenue;
        this.averageOccupancyRate = averageOccupancyRate;
        this.cancellationRate = cancellationRate;
        this.topOrigin = topOrigin;
        this.topDestination = topDestination;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public LocalDate getSnapshotDate() {
        return snapshotDate;
    }

    public void setSnapshotDate(LocalDate snapshotDate) {
        this.snapshotDate = snapshotDate;
    }

    public int getTotalBookings() {
        return totalBookings;
    }

    public void setTotalBookings(int totalBookings) {
        this.totalBookings = totalBookings;
    }

    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public double getAverageOccupancyRate() {
        return averageOccupancyRate;
    }

    public void setAverageOccupancyRate(double averageOccupancyRate) {
        this.averageOccupancyRate = averageOccupancyRate;
    }

    public double getCancellationRate() {
        return cancellationRate;
    }

    public void setCancellationRate(double cancellationRate) {
        this.cancellationRate = cancellationRate;
    }

    public String getTopOrigin() {
        return topOrigin;
    }

    public void setTopOrigin(String topOrigin) {
        this.topOrigin = topOrigin;
    }

    public String getTopDestination() {
        return topDestination;
    }

    public void setTopDestination(String topDestination) {
        this.topDestination = topDestination;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
