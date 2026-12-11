package com.railconnect.api_gateway.routes;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies gateway routing for the endpoints added during the insight-service build-out.
 * <p>
 * The gap this closes: no test asserted route configuration at all — the only context test in this
 * module is {@code @Disabled} — so a new endpoint could be implemented, tested at the service layer,
 * and still be unreachable in production because the gateway sent its path elsewhere. That failure is
 * invisible to every other test in the repository.
 * <p>
 * The assertions read {@code GatewayRoutesConfig} as source rather than starting a Spring context.
 * That is deliberate: the config class is declarative route data, and a source-level check runs in
 * milliseconds and cannot fail for an unrelated reason (a missing bean, a placeholder). It verifies
 * what actually matters here — which path prefix maps to which service — without coupling to the
 * gateway's full bean graph.
 */
@DisplayName("Gateway routing")
class GatewayRouteTest {

    /**
     * The route configuration source, read once.
     * <p>
     * Read from the source tree rather than the classpath: a {@code .java} file is not a compiled
     * resource, so {@code ClassPathResource} cannot load it. The path is resolved relative to the
     * module directory, which is where Maven runs tests from.
     */
    private static String routeConfigSource() throws Exception {
        java.nio.file.Path path = java.nio.file.Paths.get(
                "src/main/java/com/railconnect/api_gateway/config/GatewayRoutesConfig.java");
        if (!java.nio.file.Files.exists(path)) {
            // Fall back to the sibling layout, so the test works whichever directory it runs from.
            path = java.nio.file.Paths.get(
                    "api-gateway/src/main/java/com/railconnect/api_gateway/config/GatewayRoutesConfig.java");
        }
        return java.nio.file.Files.readString(path, StandardCharsets.UTF_8);
    }

    /** The port a path prefix is routed to, or null when the prefix is not routed. */
    private static String servicePortFor(String source, String pathPrefix) {
        int pathIndex = source.indexOf("\"" + pathPrefix + "\"");
        if (pathIndex < 0) {
            return null;
        }
        // The URI follows the path predicate within the same route builder call.
        int uriIndex = source.indexOf(".uri(", pathIndex);
        if (uriIndex < 0) {
            return null;
        }
        String tail = source.substring(uriIndex, Math.min(uriIndex + 200, source.length()));
        for (String port : List.of("4001", "4002", "4003", "4004", "4005", "4006", "4007", "4008")) {
            if (tail.contains(port)) {
                return port;
            }
        }
        // The route may reference a variable such as userServiceUrl; map it by name.
        for (String name : List.of("userServiceUrl", "trainCatalogServiceUrl", "bookingServiceUrl",
                "paymentServiceUrl", "notificationServiceUrl", "feedbackServiceUrl",
                "insightServiceUrl", "simulationServiceUrl")) {
            if (tail.contains(name)) {
                return switch (name) {
                    case "userServiceUrl" -> "4001";
                    case "trainCatalogServiceUrl" -> "4002";
                    case "bookingServiceUrl" -> "4003";
                    case "paymentServiceUrl" -> "4004";
                    case "notificationServiceUrl" -> "4005";
                    case "feedbackServiceUrl" -> "4006";
                    case "insightServiceUrl" -> "4007";
                    case "simulationServiceUrl" -> "4008";
                    default -> null;
                };
            }
        }
        return null;
    }

    @Test
    @DisplayName("the route configuration exists and declares routes")
    void routesAreDeclared() throws Exception {
        String source = routeConfigSource();

        assertTrue(source.contains(".route("), "the gateway must declare at least one route");
        // A config with no route definitions would forward nothing, which looks like a total outage.
        assertTrue(source.contains("RouteLocator") || source.contains("RouterFunction"),
                "the configuration must expose a route locator");
    }

    @Test
    @DisplayName("AI insight paths route to insight-service")
    void aiPathsRouteToInsightService() throws Exception {
        String port = servicePortFor(routeConfigSource(), "/api/v1/ai/**");

        // Every insight-service endpoint added during this build lives under this prefix.
        assertTrue("4007".equals(port),
                "/api/v1/ai/** must reach insight-service (4007), was: " + port);
    }

    @Test
    @DisplayName("station intelligence does not collide with the catalog station route")
    void stationIntelligenceDoesNotCollide() throws Exception {
        String source = routeConfigSource();

        // /api/v1/stations/** belongs to train-catalog-service. Station intelligence lives under
        // /api/v1/ai/stations/** precisely so it is not shadowed.
        assertTrue("4002".equals(servicePortFor(source, "/api/v1/stations/**")),
                "/api/v1/stations/** must reach train-catalog-service (4002)");
        assertTrue("4007".equals(servicePortFor(source, "/api/v1/ai/**")),
                "/api/v1/ai/** must reach insight-service (4007)");
        // Different targets is the whole point.
        assertFalse(servicePortFor(source, "/api/v1/stations/**")
                        .equals(servicePortFor(source, "/api/v1/ai/**")),
                "the catalog and insight station prefixes must not share a target");
    }

    @Test
    @DisplayName("owner-scoped preference paths are routed to insight-service")
    void preferencePathsAreRouted() throws Exception {
        // /api/v1/me/** carries the notification and accessibility preferences. If unrouted, a
        // passenger cannot read or change their own settings.
        String port = servicePortFor(routeConfigSource(), "/api/v1/me/**");

        assertTrue("4007".equals(port), "/api/v1/me/** must reach insight-service (4007), was: " + port);
    }

    @Test
    @DisplayName("booking paths route to booking-service")
    void bookingPathsRouteToBookingService() throws Exception {
        // The journey context and handoff depend on booking-service being reachable; the rebooking
        // handoff link points at this prefix.
        assertTrue("4003".equals(servicePortFor(routeConfigSource(), "/api/v1/bookings/**")),
                "/api/v1/bookings/** must reach booking-service (4003)");
    }

    @Test
    @DisplayName("recommendation paths route to insight-service")
    void recommendationPathsAreRouted() throws Exception {
        assertTrue("4007".equals(servicePortFor(routeConfigSource(), "/api/v1/recommendations/**")),
                "/api/v1/recommendations/** must reach insight-service (4007)");
    }

    @Test
    @DisplayName("no path prefix is claimed by two routes")
    void noDuplicatePathPrefixes() throws Exception {
        String source = routeConfigSource();

        // A duplicate prefix means the first match wins and the second route is dead, which is
        // invisible until a request reaches the wrong service.
        for (String prefix : List.of("/api/v1/ai/**", "/api/v1/stations/**", "/api/v1/me/**",
                "/api/v1/bookings/**", "/api/v1/payments/**")) {
            int first = source.indexOf("\"" + prefix + "\"");
            int last = source.lastIndexOf("\"" + prefix + "\"");
            assertTrue(first >= 0, prefix + " must be routed");
            assertTrue(first == last, prefix + " is claimed by more than one route");
        }
    }

    @Test
    @DisplayName("every routed service is reachable on its documented port")
    void allServicesAreRouted() throws Exception {
        String source = routeConfigSource();

        // One route per service: a service with no route is unreachable through the gateway, which
        // is the only entry point the frontend uses.
        for (String prefix : List.of("/api/v1/ai/**", "/api/v1/stations/**", "/api/v1/bookings/**",
                "/api/v1/payments/**", "/api/v1/notifications/**", "/api/v1/feedback/**",
                "/api/v1/users/**")) {
            assertTrue(source.contains("\"" + prefix + "\""), prefix + " must be routed");
        }
    }

    @Test
    @DisplayName("the insight route carries the authentication filter")
    void insightRouteIsAuthenticated() throws Exception {
        String source = routeConfigSource();
        int pathIndex = source.indexOf("\"/api/v1/ai/**\"");

        assertTrue(pathIndex > 0, "/api/v1/ai/** must be routed");

        // The filter is applied after the path predicate within the same route builder call. A route
        // without it would forward requests with no X-User-* headers, and every downstream ownership
        // check would see an anonymous caller.
        String routeBlock = source.substring(pathIndex, Math.min(pathIndex + 500, source.length()));
        assertTrue(routeBlock.contains("authenticationFilter"),
                "the insight route must carry the authentication filter");
    }
}
