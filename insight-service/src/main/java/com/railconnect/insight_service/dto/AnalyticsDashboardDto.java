package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalyticsDashboardDto {
    private LocalDate snapshotDate;
    private int totalBookings;
    private BigDecimal totalRevenue;
    private double averageOccupancyRate;
    private double cancellationRate;
    private String topOrigin;
    private String topDestination;
    private long activeUsersCount;
}
