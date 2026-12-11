package com.railconnect.insight_service.alternative;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * One candidate alternative journey, with the provenance needed to judge it.
 * <p>
 * Every quote carries {@code sourceAsOf} and {@code expiresAt}. A fare or seat count is a
 * point-in-time observation: presenting one without saying when it was taken, or letting it outlive
 * its validity, invites a passenger to act on a price or seat that no longer exists.
 *
 * @param trainNumber      the train's public number
 * @param trainName        the train's public name
 * @param origin           origin station code
 * @param destination      destination station code
 * @param departureTime    scheduled departure, ISO-8601
 * @param arrivalTime      scheduled arrival, ISO-8601
 * @param totalDuration    journey duration
 * @param arrivalDelta     minutes later than the original arrival; negative is earlier
 * @param transfers        number of changes; 0 is a direct train
 * @param travelClass      the class quoted
 * @param fare             quoted fare; null when the catalog did not return one
 * @param availabilityStatus availability as reported (e.g. AVAILABLE, WAITLIST, RAC)
 * @param confirmedSeats   confirmed seats available, when reported
 * @param sourceAsOf       when the catalog observed these values
 * @param expiresAt        when this quote stops being valid
 * @param score            the deterministic ranking score
 * @param rankReasons      human-readable explanation of the score, in order
 */
public record AlternativeOption(
        String trainNumber,
        String trainName,
        String origin,
        String destination,
        Instant departureTime,
        Instant arrivalTime,
        Duration totalDuration,
        Long arrivalDelta,
        int transfers,
        String travelClass,
        BigDecimal fare,
        String availabilityStatus,
        Integer confirmedSeats,
        Instant sourceAsOf,
        Instant expiresAt,
        double score,
        java.util.List<String> rankReasons) {

    /** True when this quote is past its validity and must not be presented as current. */
    public boolean isExpiredAt(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    /** True when the option is bookable now rather than waitlisted. */
    public boolean isConfirmed() {
        return confirmedSeats != null && confirmedSeats > 0
                || "AVAILABLE".equalsIgnoreCase(availabilityStatus);
    }
}
