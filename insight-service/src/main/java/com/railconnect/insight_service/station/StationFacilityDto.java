package com.railconnect.insight_service.station;

import java.time.Instant;

/**
 * One facility fact as reported to a caller, with the provenance needed to judge it.
 *
 * @param category the facility category
 * @param status   AVAILABLE, UNAVAILABLE, UNKNOWN or STALE
 * @param detail   optional free-text detail; never the source of truth
 * @param source   who asserts this; null when status is UNKNOWN
 * @param owner    who operates it, when known
 * @param verifiedAt when the source last verified it
 * @param validTo  when the assertion stops being current; null means no expiry
 * @param asOf     when this answer was produced
 */
public record StationFacilityDto(
        FacilityCategory category,
        FactStatus status,
        String detail,
        String source,
        String owner,
        Instant verifiedAt,
        Instant validTo,
        Instant asOf) {

    /**
     * A category with no registry entry.
     * <p>
     * Reported explicitly rather than omitted: a caller that receives nothing cannot distinguish
     * "this station has no lift" from "we have no data", and would be forced to guess.
     */
    public static StationFacilityDto unknown(FacilityCategory category, Instant asOf) {
        return new StationFacilityDto(category, FactStatus.UNKNOWN, null, null, null, null, null, asOf);
    }

    /** True when this fact should be presented as a trustworthy current answer. */
    public boolean isTrustworthy() {
        return status == FactStatus.AVAILABLE || status == FactStatus.UNAVAILABLE;
    }
}
