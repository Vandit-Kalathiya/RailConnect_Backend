package com.railconnect.insight_service.analytics;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The catalog of dashboard metrics (T25 / Notion Feature 15).
 * <p>
 * A metric that appears on a staff dashboard but is not defined here does not appear at all. The
 * catalog is what makes a displayed number answerable: what it means, who owns it, how it is
 * computed, and how fresh it must be to be worth showing.
 * <p>
 * The freshness SLA is the part that matters operationally. A KPI with no staleness bound is a number
 * an operator cannot act on — a "42 delayed trains" reading from six hours ago looks identical to a
 * current one, and acting on it is worse than having no figure.
 */
public final class MetricCatalog {

    private static final List<MetricDefinition> METRICS = List.of(
            new MetricDefinition(
                    "total_bookings",
                    "Total Bookings",
                    "Count of confirmed bookings in the reporting window.",
                    "COUNT(booking WHERE status = CONFIRMED)",
                    "operations",
                    Duration.ofHours(1),
                    Unit.COUNT),
            new MetricDefinition(
                    "total_revenue",
                    "Total Revenue",
                    "Captured payment amount in the reporting window, in INR.",
                    "SUM(payment.capturedAmount)",
                    "finance",
                    Duration.ofHours(1),
                    Unit.CURRENCY_INR),
            new MetricDefinition(
                    "active_users",
                    "Active Users",
                    "Distinct users with at least one booking in the reporting window.",
                    "COUNT(DISTINCT booking.userId)",
                    "operations",
                    Duration.ofHours(6),
                    Unit.COUNT),
            new MetricDefinition(
                    "punctuality_rate",
                    "Punctuality Rate",
                    "Share of services arriving within the punctuality tolerance.",
                    "on_time_services / total_services",
                    "operations",
                    Duration.ofMinutes(30),
                    Unit.PERCENTAGE),
            new MetricDefinition(
                    "cancellation_rate",
                    "Cancellation Rate",
                    "Share of bookings cancelled after confirmation.",
                    "cancelled_bookings / total_bookings",
                    "operations",
                    Duration.ofHours(1),
                    Unit.PERCENTAGE),
            new MetricDefinition(
                    "average_delay_minutes",
                    "Average Delay",
                    "Mean delay across services in the window.",
                    "SUM(delay_minutes) / COUNT(services)",
                    "operations",
                    Duration.ofMinutes(30),
                    Unit.MINUTES),
            new MetricDefinition(
                    "open_disruptions",
                    "Open Disruptions",
                    "Disruption cases currently in OPEN status.",
                    "COUNT(disruption_case WHERE status = OPEN)",
                    "operations",
                    Duration.ofMinutes(15),
                    Unit.COUNT));

    private MetricCatalog() {
    }

    /** Every catalogued metric. */
    public static List<MetricDefinition> all() {
        return METRICS;
    }

    /** Looks up a metric by id. */
    public static Optional<MetricDefinition> find(String metricId) {
        return METRICS.stream().filter(m -> m.id().equals(metricId)).findFirst();
    }

    /**
     * Whether {@code metricId} is a catalogued metric.
     * <p>
     * Used to reject a narrative that cites a figure the dashboard never displayed: a claim about an
     * uncatalogued metric cannot be reconciled against anything.
     */
    public static boolean isKnown(String metricId) {
        return find(metricId).isPresent();
    }

    /** The freshness SLA for a metric, or a conservative default when it is not catalogued. */
    public static Duration freshnessSla(String metricId) {
        return find(metricId).map(MetricDefinition::maxAge).orElse(Duration.ZERO);
    }

    /**
     * One metric definition.
     *
     * @param id          stable identifier, used as the key in a snapshot
     * @param label       human-readable name
     * @param description what the metric means
     * @param formula     how it is computed, so a reader can reconcile it
     * @param owner       the team accountable for it
     * @param maxAge      how old a value may be before it must not be shown as current
     * @param unit        the unit, so a number is not displayed bare
     */
    public record MetricDefinition(String id, String label, String description, String formula,
                                   String owner, Duration maxAge, Unit unit) {
    }

    /** Units a metric may be expressed in. */
    public enum Unit {
        COUNT,
        CURRENCY_INR,
        PERCENTAGE,
        MINUTES
    }

}
