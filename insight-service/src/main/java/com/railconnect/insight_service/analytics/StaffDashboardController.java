package com.railconnect.insight_service.analytics;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.insight_service.service.AnalyticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Staff railway intelligence dashboard endpoints (T25 / Notion Feature 15).
 * <p>
 * Restricted to {@code ROLE_ADMIN}, {@code ROLE_OPERATOR} and {@code ROLE_ANALYST}. A passenger must
 * not reach network-wide operational data, and the role is read from the injected header at the
 * gateway — never from a request parameter, which would be a permission the client grants itself.
 * <p>
 * No passenger PII is exposed. Every metric here is an aggregate, and the dashboard never returns a
 * booking, a PNR or a passenger identity.
 */
@RestController
@RequestMapping("/api/v1/ai/analytics")
public class StaffDashboardController {

    private final StaffDashboardService staffDashboardService;
    private final AnalyticsService analyticsService;

    public StaffDashboardController(StaffDashboardService staffDashboardService,
                                    AnalyticsService analyticsService) {
        this.staffDashboardService = staffDashboardService;
        this.analyticsService = analyticsService;
    }

    /**
     * The dashboard: catalogued metrics with their freshness, plus the reporting window used.
     * <p>
     * Returns 403 for a caller without a permitted role, rather than an empty dashboard. An empty
     * payload would look like "no data" and hide the fact that access was refused.
     */
    @GetMapping("/staff-dashboard")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
    public ResponseEntity<ApiResponse<StaffDashboardView>> getStaffDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {

        String correlationId = CorrelationContext.getCorrelationId();

        // The role annotation already gates access; this is a defence in depth check so the
        // controller cannot serve data if the annotation is ever removed or misapplied.
        if (!staffDashboardService.canReadDashboard()) {
            return ResponseEntity.status(403).body(ApiResponse.error("FORBIDDEN",
                    "This dashboard is available to operations, analyst and admin roles.",
                    correlationId));
        }

        var window = staffDashboardService.resolveWindow(from, to);
        var dashboard = analyticsService.getAnalyticsDashboard();

        // Metrics are built from the persisted snapshot. A snapshot with no data yields no metric
        // views rather than fabricated ones — the service reports absence as absence.
        Map<String, Double> metricValues = new LinkedHashMap<>();
        boolean hasData = dashboard != null && dashboard.isHasData();
        if (hasData) {
            metricValues.put("total_bookings", (double) dashboard.getTotalBookings());
            metricValues.put("total_revenue", dashboard.getTotalRevenue() != null
                    ? dashboard.getTotalRevenue().doubleValue() : null);
            metricValues.put("cancellation_rate", dashboard.getCancellationRate());
            // An unavailable active-user count is omitted rather than sent as zero: zero is a
            // reading, and the dashboard must not show one it does not have.
            if (dashboard.isActiveUsersAvailable()) {
                metricValues.put("active_users", (double) dashboard.getActiveUsersCount());
            }
        }

        // Freshness is judged against the snapshot's own asOf, falling back to the snapshot date.
        Instant snapshotAsOf = dashboard != null
                ? (dashboard.getAsOf() != null ? dashboard.getAsOf()
                        : (dashboard.getSnapshotDate() != null
                                ? dashboard.getSnapshotDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant()
                                : null))
                : null;

        var metricViews = staffDashboardService.buildMetricViews(metricValues, snapshotAsOf);

        return ResponseEntity.ok(ApiResponse.success(
                new StaffDashboardView(
                        true,
                        window,
                        metricViews,
                        hasData,
                        snapshotAsOf,
                        Instant.now()),
                "Staff dashboard retrieved", correlationId));
    }

    /**
     * The AI operational narrative, validated against the metrics it was given.
     * <p>
     * When the narrative cites figures that were not supplied, {@code withheld} is true and
     * {@code narrative} is null. The caller must render the reason, never the narrative: an operator
     * cannot tell which parts of a fluent paragraph are grounded, so a partially-trusted narrative is
     * not returned at all.
     */
    @GetMapping("/staff-narrative")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_ANALYST})
    public ResponseEntity<ApiResponse<NarrativeView>> getStaffNarrative() {
        String correlationId = CorrelationContext.getCorrelationId();

        if (!staffDashboardService.canReadDashboard()) {
            return ResponseEntity.status(403).body(ApiResponse.error("FORBIDDEN",
                    "This dashboard is available to operations, analyst and admin roles.", correlationId));
        }

        var insight = analyticsService.getAiOperationalInsights();
        if (insight == null || insight.getSummary() == null) {
            return ResponseEntity.ok(ApiResponse.success(
                    new NarrativeView(false, null, false, "No operational insight is available."),
                    "No narrative available", correlationId));
        }

        // The figures the model was allowed to use. A narrative citing anything else is withheld.
        Map<String, Double> supplied = new LinkedHashMap<>();
        var dashboard = analyticsService.getAnalyticsDashboard();
        if (dashboard != null && dashboard.isHasData()) {
            supplied.put("total_bookings", (double) dashboard.getTotalBookings());
            supplied.put("total_revenue", dashboard.getTotalRevenue() != null
                    ? dashboard.getTotalRevenue().doubleValue() : null);
            supplied.put("cancellation_rate", dashboard.getCancellationRate());
            if (dashboard.isActiveUsersAvailable()) {
                supplied.put("active_users", (double) dashboard.getActiveUsersCount());
            }
        }

        var validation = staffDashboardService.validateNarrative(insight.getSummary(), supplied);
        if (!validation.valid()) {
            return ResponseEntity.ok(ApiResponse.success(
                    new NarrativeView(true, null, true, validation.message()),
                    "Narrative withheld: it cited figures that were not supplied", correlationId));
        }

        return ResponseEntity.ok(ApiResponse.success(
                new NarrativeView(true, insight.getSummary(), false, null),
                "Narrative retrieved", correlationId));
    }

    /** The dashboard payload. */
    public record StaffDashboardView(boolean permitted, StaffDashboardService.WindowBounds window,
                                     Map<String, StaffDashboardService.MetricView> metrics,
                                     boolean hasData, Instant snapshotAsOf, Instant servedAt) {
    }

    /** A validated narrative, or the reason it was withheld. */
    public record NarrativeView(boolean available, String narrative, boolean withheld, String reason) {
    }
}
