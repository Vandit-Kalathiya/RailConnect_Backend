package com.railconnect.insight_service.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class AnalyticsDashboardDto {
    private LocalDate snapshotDate;
    private int totalBookings;
    private BigDecimal totalRevenue;
    private double averageOccupancyRate;
    private double cancellationRate;
    private String topOrigin;
    private String topDestination;
    private long activeUsersCount;

    public AnalyticsDashboardDto() {}

    public AnalyticsDashboardDto(LocalDate snapshotDate, int totalBookings, BigDecimal totalRevenue, double averageOccupancyRate, double cancellationRate, String topOrigin, String topDestination, long activeUsersCount) {
        this.snapshotDate = snapshotDate;
        this.totalBookings = totalBookings;
        this.totalRevenue = totalRevenue;
        this.averageOccupancyRate = averageOccupancyRate;
        this.cancellationRate = cancellationRate;
        this.topOrigin = topOrigin;
        this.topDestination = topDestination;
        this.activeUsersCount = activeUsersCount;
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

    public long getActiveUsersCount() {
        return activeUsersCount;
    }

    public void setActiveUsersCount(long activeUsersCount) {
        this.activeUsersCount = activeUsersCount;
    }
}
