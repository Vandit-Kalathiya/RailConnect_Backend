package com.railconnect.insight_service.analytics;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies staff dashboard access control, bounded windows and metric freshness.
 * <p>
 * Two properties carry the weight: a passenger must not reach network-wide operational data, and a
 * stale figure must not be presented as current — a "42 delayed trains" reading from six hours ago
 * looks identical to a current one, and acting on it is worse than having no figure.
 */
@DisplayName("Staff dashboard")
class StaffDashboardServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private StaffDashboardService service;

    @BeforeEach
    void setUp() {
        service = new StaffDashboardService(new NarrativeClaimValidator(),
                Clock.fixed(NOW, ZoneOffset.UTC));
        UserContext.clear();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private void authenticateAs(String... roles) {
        UserContext.set("staff-1", "staff@railconnect.test", List.of(roles), true);
    }

    // ------------------------------------------------------------ RBAC

    @Test
    @DisplayName("an unauthenticated caller cannot read the dashboard")
    void unauthenticatedCannotRead() {
        assertFalse(service.canReadDashboard());
    }

    @Test
    @DisplayName("a passenger cannot read the dashboard")
    void passengerCannotRead() {
        // Network-wide operational data is not a passenger's to see.
        authenticateAs(SecurityConstants.ROLE_USER);

        assertFalse(service.canReadDashboard());
    }

    @Test
    @DisplayName("admin, operator and analyst can read the dashboard")
    void permittedRolesCanRead() {
        authenticateAs(SecurityConstants.ROLE_ADMIN);
        assertTrue(service.canReadDashboard());

        authenticateAs(SecurityConstants.ROLE_OPERATOR);
        assertTrue(service.canReadDashboard());

        authenticateAs(SecurityConstants.ROLE_ANALYST);
        assertTrue(service.canReadDashboard());
    }

    @Test
    @DisplayName("a dispatcher role alone cannot read the dashboard")
    void dispatcherAloneCannotRead() {
        // Not in the permitted set: the dashboard is network-wide intelligence, a different
        // audience from dispatch operations.
        authenticateAs(SecurityConstants.ROLE_DISPATCHER);

        assertFalse(service.canReadDashboard());
    }

    @Test
    @DisplayName("the permitted set is explicit")
    void permittedRolesAreExplicit() {
        assertEquals(3, StaffDashboardService.PERMITTED_ROLES.size());
        assertTrue(StaffDashboardService.PERMITTED_ROLES.contains(SecurityConstants.ROLE_ADMIN));
        assertTrue(StaffDashboardService.PERMITTED_ROLES.contains(SecurityConstants.ROLE_OPERATOR));
        assertTrue(StaffDashboardService.PERMITTED_ROLES.contains(SecurityConstants.ROLE_ANALYST));
    }

    // ------------------------------------------------------------ bounded windows

    @Test
    @DisplayName("an unbounded window is clamped to the maximum")
    void unboundedWindowIsClamped() {
        // A ten-year range requested explicitly must not produce a ten-year scan.
        var bounds = service.resolveWindow(NOW.minus(Duration.ofDays(3650)), NOW);

        assertTrue(bounds.clamped());
        assertEquals(StaffDashboardService.MAX_WINDOW, Duration.between(bounds.from(), bounds.to()));
    }

    @Test
    @DisplayName("a window within the maximum is not clamped")
    void smallWindowIsNotClamped() {
        var bounds = service.resolveWindow(NOW.minus(Duration.ofDays(3)), NOW);

        assertFalse(bounds.clamped());
        assertEquals(Duration.ofDays(3), Duration.between(bounds.from(), bounds.to()));
    }

    @Test
    @DisplayName("a missing window defaults to seven days")
    void missingWindowDefaults() {
        var bounds = service.resolveWindow(null, null);

        assertEquals(StaffDashboardService.DEFAULT_WINDOW, Duration.between(bounds.from(), bounds.to()));
        assertEquals(NOW, bounds.to());
    }

    @Test
    @DisplayName("a future end is pulled back to now")
    void futureEndIsPulledBack() {
        // A window ending in the future would ask for data that cannot exist.
        var bounds = service.resolveWindow(NOW.minus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(5)));

        assertEquals(NOW, bounds.to());
    }

    @Test
    @DisplayName("an inverted range falls back to the default window")
    void invertedRangeFallsBack() {
        var bounds = service.resolveWindow(NOW.plus(Duration.ofDays(5)), NOW.minus(Duration.ofDays(5)));

        assertTrue(bounds.clamped());
        assertEquals(StaffDashboardService.DEFAULT_WINDOW, Duration.between(bounds.from(), bounds.to()));
    }

    // ------------------------------------------------------------ freshness

    @Test
    @DisplayName("a fresh metric is labelled FRESH")
    void freshMetricIsLabelled() {
        // total_bookings has a one-hour SLA.
        var snapshot = NOW.minus(Duration.ofMinutes(10));
        var views = service.buildMetricViews(Map.of("total_bookings", 14520.0), snapshot);

        assertEquals(StaffDashboardService.Freshness.FRESH,
                views.get("total_bookings").freshness());
        assertNotNull(views.get("total_bookings").label());
    }

    @Test
    @DisplayName("a metric past its SLA is labelled STALE")
    void staleMetricIsLabelled() {
        // Three hours against a one-hour SLA.
        var snapshot = NOW.minus(Duration.ofHours(3));
        var views = service.buildMetricViews(Map.of("total_bookings", 14520.0), snapshot);

        // Presenting this as current would invite action on a reading that may already be wrong.
        assertEquals(StaffDashboardService.Freshness.STALE,
                views.get("total_bookings").freshness());
        assertEquals(Duration.ofHours(3).toSeconds(), views.get("total_bookings").ageSeconds());
    }

    @Test
    @DisplayName("per-metric SLAs are respected")
    void perMetricSlasAreRespected() {
        // punctuality_rate has a 30-minute SLA, active_users has six hours.
        var snapshot = NOW.minus(Duration.ofHours(1));
        var views = service.buildMetricViews(
                Map.of("punctuality_rate", 0.87, "active_users", 5000.0), snapshot);

        assertEquals(StaffDashboardService.Freshness.STALE, views.get("punctuality_rate").freshness());
        assertEquals(StaffDashboardService.Freshness.FRESH, views.get("active_users").freshness());
    }

    @Test
    @DisplayName("an uncatalogued metric is labelled UNCATALOGUED")
    void uncataloguedMetricIsLabelled() {
        var views = service.buildMetricViews(Map.of("invented_metric", 42.0), NOW);

        // An operator cannot act on a number whose meaning and owner are unknown.
        assertEquals(StaffDashboardService.Freshness.UNCATALOGUED,
                views.get("invented_metric").freshness());
        assertNull(views.get("invented_metric").owner());
    }

    @Test
    @DisplayName("a snapshot with no timestamp yields UNKNOWN freshness")
    void missingSnapshotTimeYieldsUnknown() {
        var views = service.buildMetricViews(Map.of("total_bookings", 14520.0), null);

        assertEquals(StaffDashboardService.Freshness.UNCATALOGUED,
                views.get("total_bookings").freshness());
        assertNull(views.get("total_bookings").ageSeconds());
    }

    @Test
    @DisplayName("a null metric map yields no views rather than throwing")
    void nullMetricMapYieldsNothing() {
        assertTrue(service.buildMetricViews(null, NOW).isEmpty());
    }

    @Test
    @DisplayName("each view carries its unit and owner")
    void viewsCarryUnitAndOwner() {
        var views = service.buildMetricViews(Map.of("total_revenue", 18250000.0), NOW);

        assertEquals(MetricCatalog.Unit.CURRENCY_INR, views.get("total_revenue").unit());
        assertEquals("finance", views.get("total_revenue").owner());
    }

    // ------------------------------------------------------------ narrative delegation

    @Test
    @DisplayName("a narrative citing an unsupplied figure is not returned as valid")
    void fabricatedNarrativeIsNotValid() {
        var outcome = service.validateNarrative("Bookings reached 99,999.",
                Map.of("total_bookings", 14520.0));

        assertFalse(outcome.valid());
    }

    // ------------------------------------------------------------ catalog

    @Test
    @DisplayName("every catalogued metric has an owner and an SLA")
    void everyMetricIsFullyDefined() {
        for (var metric : MetricCatalog.all()) {
            assertNotNull(metric.id());
            assertNotNull(metric.label());
            // A metric with no owner is one nobody is accountable for.
            assertNotNull(metric.owner(), metric.id() + " has no owner");
            // A metric with no freshness bound cannot be judged current or stale.
            assertTrue(metric.maxAge().toSeconds() > 0, metric.id() + " has no freshness SLA");
            assertNotNull(metric.formula(), metric.id() + " has no stated formula");
        }
    }

    @Test
    @DisplayName("an unknown metric is not recognised")
    void unknownMetricIsNotRecognised() {
        assertFalse(MetricCatalog.isKnown("invented_metric"));
        assertTrue(MetricCatalog.isKnown("total_bookings"));
        assertTrue(MetricCatalog.find("total_bookings").isPresent());
    }
}
