package com.railconnect.insight_service.station;

import java.time.Instant;
import java.util.List;

/**
 * The station intelligence answer for one station.
 *
 * @param stationCode  the resolved canonical code
 * @param stationName  the name from the catalog, when it could be resolved
 * @param resolvedFrom the raw input when it differed from {@code stationCode}, so an alias
 *                     resolution is visible rather than silent
 * @param facilities   one entry per known category, including UNKNOWN ones
 * @param alerts       live alerts, empty when no authoritative feed exists
 * @param alertsAvailable whether a live alert feed was reachable; false means "not checked",
 *                     which is different from "no alerts"
 * @param crowdLevel   always null today — there is no crowd feed, and inventing one would be
 *                     exactly the fabrication the blueprint forbids
 * @param crowdAvailable whether crowd data exists at all
 * @param asOf         when this answer was produced
 */
public record StationIntelligenceDto(
        String stationCode,
        String stationName,
        String resolvedFrom,
        List<StationFacilityDto> facilities,
        List<StationAlertDto> alerts,
        boolean alertsAvailable,
        String crowdLevel,
        boolean crowdAvailable,
        Instant asOf) {
}
