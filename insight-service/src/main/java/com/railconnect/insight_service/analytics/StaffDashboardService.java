package com.railconnect.insight_service.analytics;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Staff railway intelligence dashboard (T25 / Notion Feature 15).
 * <p>
 * Three controls govern what an operator sees:
 * <ol>
 *   <li><b>RBAC.</b> Only {@code ROLE_ADMIN}, {@code ROLE_OPERATOR} and {@code ROLE_ANALYST}. A
 *       passenger must not reach network-wide operational data.</li>
 *   <li><b>Freshness.</b> Every metric is shown with its age against the catalog's SLA. A stale
 *       figure is labelled stale rather than presented as current, because a "42 delayed trains"
 *       reading from six hours ago looks identical to a current one and acting on it is worse than
 *       having no figure.</li>
 *   <li><b>Narrative validation.</b> A generated narrative is checked against the snapshot it was
 *       given; a figure that was not supplied is reported, not silently shown.</li>
 * </ol>
 * <p>
 * No passenger PII is included. Operational metrics are aggregates; the dashboard never exposes a
 * booking, a PNR, or a passenger identity.
 */
@Service
public class StaffDashboardService {

    private static final Logger log = LoggerFactory.getLogger(StaffDashboardService.class);

    /** The roles permitted to read the staff dashboard. */
    static final List<String> PERMITTED_ROLES = List.of(
            SecurityConstants.ROLE_ADMIN,
            SecurityConstants.ROLE_OPERATOR,
            SecurityConstants.ROLE_ANALYST);

    /** Hard bound on the reporting window, so a query cannot be asked for an unbounded range. */
    static final Duration MAX_WINDOW = Duration.ofDays(90);

    /** Default window when the caller does not specify one. */
    static final Duration DEFAULT_WINDOW = Duration.ofDays(7);

    private final NarrativeClaimValidator narrativeValidator;
    private final Clock clock;

    public StaffDashboardService(NarrativeClaimValidator narrativeValidator, Clock clock) {
        this.narrativeValidator = narrativeValidator;
        this.clock = clock;
    }

    /**
     * Whether the current caller may read the staff dashboard.
     * <p>
     * Read from the authenticated context, never from a request parameter: a role supplied by the
     * client would be a permission the client grants itself.
     */
    public boolean canReadDashboard() {
        if (!UserContext.isAuthenticated()) {
            return false;
        }
        return UserContext.hasAnyRole(PERMITTED_ROLES.toArray(String[]::new));
    }

    /**
     * Clamps a requested reporting window to the permitted maximum.
     * <p>
     * Bounded rather than rejected: an operator asking for a year gets the last 90 days and is told
     * the window was clamped, which is more useful than an error and still prevents the unbounded
     * scan.
     */
    public WindowBounds resolveWindow(Instant from, Instant to) {
        Instant now = clock.instant();
        Instant effectiveTo = to != null && !to.isAfter(now) ? to : now;
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(DEFAULT_WINDOW);

        boolean clamped = false;
        if (effectiveFrom.isAfter(effectiveTo)) {
            // An inverted range is not a query; treat it as the default window.
            effectiveFrom = effectiveTo.minus(DEFAULT_WINDOW);
            clamped = true;
        }
        if (Duration.between(effectiveFrom, effectiveTo).compareTo(MAX_WINDOW) > 0) {
            effectiveFrom = effectiveTo.minus(MAX_WINDOW);
            clamped = true;
        }
        return new WindowBounds(effectiveFrom, effectiveTo, clamped);
    }

    /**
     * Labels each metric's freshness against its catalogued SLA.
     *
     * @param metricValues metric id to value
     * @param snapshotAsOf when the snapshot was taken
     */
    public Map<String, MetricView> buildMetricViews(Map<String, Double> metricValues, Instant snapshotAsOf) {
        Map<String, MetricView> views = new LinkedHashMap<>();
        if (metricValues == null) {
            return views;
        }
        Instant now = clock.instant();

        for (Map.Entry<String, Double> entry : metricValues.entrySet()) {
            String id = entry.getKey();
            var definition = MetricCatalog.find(id);

            // A metric with no catalog entry is labelled UNCATALOGUED rather than shown as a normal
            // figure: an operator cannot act on a number whose meaning and owner are unknown.
            if (definition.isEmpty() || snapshotAsOf == null) {
                views.put(id, new MetricView(id, definition.map(MetricCatalog.MetricDefinition::label).orElse(id),
                        entry.getValue(), definition.map(MetricCatalog.MetricDefinition::unit).orElse(null),
                        snapshotAsOf, null, Freshness.UNCATALOGUED,
                        definition.map(MetricCatalog.MetricDefinition::owner).orElse(null)));
                continue;
            }

            Duration age = Duration.between(snapshotAsOf, now);
            long ageSeconds = Math.max(0, age.toSeconds());
            Duration sla = definition.get().maxAge();
            Freshness freshness = ageSeconds <= sla.toSeconds() ? Freshness.FRESH : Freshness.STALE;

            views.put(id, new MetricView(id, definition.get().label(), entry.getValue(),
                    definition.get().unit(), snapshotAsOf, ageSeconds, freshness, definition.get().owner()));
        }
        return views;
    }

    /**
     * Validates a narrative against the metrics it was given, refusing to return one that cites
     * figures the operator was never shown.
     */
    public NarrativeClaimValidator.ValidationOutcome validateNarrative(String narrative,
                                                                      Map<String, Double> suppliedMetrics) {
        var outcome = narrativeValidator.validate(narrative, suppliedMetrics);
        if (!outcome.valid()) {
            log.warn("Withholding an operational narrative: {}", outcome.message());
        }
        return outcome;
    }

    /** How fresh a metric is against its catalogued SLA. */
    public enum Freshness {
        /** Within the SLA. */
        FRESH,
        /** Past the SLA. Must not be presented as current. */
        STALE,
        /** No catalog entry, so no SLA and no defined meaning. */
        UNCATALOGUED,
        /** No snapshot timestamp, so freshness cannot be determined. */
        UNKNOWN
    }

    /**
     * One metric as shown to an operator.
     *
     * @param metricId   the catalog id
     * @param label      the display name
     * @param value      the value
     * @param unit       the unit
     * @param snapshotAsOf when the value was observed
     * @param ageSeconds how old it is, or null when undeterminable
     * @param freshness  whether it is within its SLA
     * @param owner      the accountable team
     */
    public record MetricView(String metricId, String label, Double value, MetricCatalog.Unit unit,
                             Instant snapshotAsOf, Long ageSeconds, Freshness freshness, String owner) {
    }

    /**
     * A bounded reporting window.
     *
     * @param from    the effective start
     * @param to      the effective end
     * @param clamped whether the requested window was narrowed to fit the maximum
     */
    public record WindowBounds(Instant from, Instant to, boolean clamped) {
    }
}
