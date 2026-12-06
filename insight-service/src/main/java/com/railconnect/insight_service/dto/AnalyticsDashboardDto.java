package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Operational KPI snapshot for the staff analytics dashboard.
 * <p>
 * Every figure here must originate from a persisted {@code analytics_snapshots} row. When no
 * snapshot exists the response reports {@code status = INSUFFICIENT_DATA} with zeroed metrics
 * rather than plausible-looking constants: an operator cannot tell a fabricated 14,520 bookings
 * from a real one once it is rendered, so inventing a figure is worse than reporting none.
 * <p>
 * The original eight fields keep their names and order for backward compatibility.
 */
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

    /**
     * Active passengers. There is no persisted source for this figure today, so it is reported
     * as 0 and {@code activeUsersAvailable} is false. It is never estimated.
     */
    private long activeUsersCount;

    /** Whether {@code activeUsersCount} is backed by real data. */
    private boolean activeUsersAvailable;

    /** {@code AVAILABLE} when a snapshot exists, otherwise {@code INSUFFICIENT_DATA}. */
    private String status;

    /** Human-readable explanation of the status, suitable for display. */
    private String message;

    /** When the underlying snapshot was captured; null when no snapshot exists. */
    private java.time.Instant asOf;

    /** Convenience flag so callers need not string-match {@code status}. */
    private boolean hasData;

    /**
     * Backward-compatible constructor matching the original eight-field shape.
     * Provenance defaults to "available", which is correct for the snapshot-mapping path.
     */
    public AnalyticsDashboardDto(LocalDate snapshotDate, int totalBookings, BigDecimal totalRevenue,
                                 double averageOccupancyRate, double cancellationRate,
                                 String topOrigin, String topDestination, long activeUsersCount) {
        this(snapshotDate, totalBookings, totalRevenue, averageOccupancyRate, cancellationRate,
                topOrigin, topDestination, activeUsersCount, false,
                "AVAILABLE", null, null, true);
    }
}
