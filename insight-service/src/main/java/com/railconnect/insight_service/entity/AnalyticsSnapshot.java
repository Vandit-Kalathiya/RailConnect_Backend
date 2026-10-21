package com.railconnect.insight_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "analytics_snapshots")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsSnapshot {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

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
    @Builder.Default
    private Instant createdAt = Instant.now();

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
}
