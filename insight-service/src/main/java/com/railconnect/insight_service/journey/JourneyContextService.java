package com.railconnect.insight_service.journey;

import com.railconnect.insight_service.ai.tools.BookingServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Resolves and assembles the journey context for a passenger (T15 / Notion Feature 03).
 * <p>
 * Two rules govern everything here:
 * <ol>
 *   <li><b>Ownership is enforced by the source, not by filtering afterwards.</b> The caller's
 *       identity is forwarded so booking-service scopes the query. Fetching everything and filtering
 *       in this service would mean holding other passengers' data in memory, where a single bug
 *       exposes it.</li>
 *   <li><b>Ambiguity is surfaced, never guessed.</b> If a passenger has several active journeys and
 *       the request does not identify one, the answer is a structured prompt asking which — not an
 *       arbitrary pick that could describe the wrong trip.</li>
 * </ol>
 */
@Service
public class JourneyContextService {

    private static final Logger log = LoggerFactory.getLogger(JourneyContextService.class);

    /** How many bookings to consider when resolving an active journey. */
    private static final int JOURNEY_LOOKUP_SIZE = 20;

    private final BookingServiceClient bookingServiceClient;
    private final Clock clock;

    public JourneyContextService(BookingServiceClient bookingServiceClient, Clock clock) {
        this.bookingServiceClient = bookingServiceClient;
        this.clock = clock;
    }

    /**
     * Resolves which journey the caller means.
     *
     * @param callerUserId the authenticated caller; required
     * @param journeyId    an explicit booking id, when the caller supplied one
     * @return the resolved journey, an ambiguity listing, or nothing when none applies
     */
    @Transactional(readOnly = true)
    public Resolution resolveJourney(String callerUserId, String journeyId) {
        Instant now = clock.instant();

        if (callerUserId == null || callerUserId.isBlank()) {
            return Resolution.denied("An authenticated passenger is required to read journey details.");
        }

        List<BookingServiceClient.JourneySummary> journeys =
                bookingServiceClient.getJourneysForUser(callerUserId, 0, JOURNEY_LOOKUP_SIZE)
                        .orElse(null);

        if (journeys == null) {
            // The source was unreachable. Reporting "no journeys" would be indistinguishable from a
            // passenger genuinely having none, so this is an explicit failure instead.
            return Resolution.unavailable("Journey details are temporarily unavailable.");
        }

        if (journeyId != null && !journeyId.isBlank()) {
            // An explicit id must match one of the caller's own journeys. booking-service already
            // scoped the list, so anything not present here is either not theirs or does not exist —
            // and the two must be indistinguishable to avoid confirming another passenger's booking.
            Optional<BookingServiceClient.JourneySummary> match = journeys.stream()
                    .filter(j -> journeyId.equals(j.id()))
                    .findFirst();
            return match.map(j -> Resolution.found(toContext(j, now)))
                    .orElseGet(() -> Resolution.notFound(
                            "No journey with that reference was found for your account."));
        }

        List<BookingServiceClient.JourneySummary> active = journeys.stream()
                .filter(JourneyContextService::isActive)
                .toList();

        if (active.isEmpty()) {
            return Resolution.notFound("You have no upcoming journeys to show.");
        }
        if (active.size() == 1) {
            return Resolution.found(toContext(active.get(0), now));
        }

        // More than one active journey and no id given: asking is the only safe answer.
        log.debug("Journey resolution is ambiguous: {} active journeys for the caller", active.size());
        return Resolution.ambiguous(active.stream()
                .map(j -> new JourneyOption(j.id(), j.trainNumber(), j.trainName(),
                        j.originStationCode(), j.destinationStationCode(), j.travelDate()))
                .toList());
    }

    /**
     * Assembles the context for a journey the caller owns.
     * <p>
     * Returns empty when the journey is not the caller's, so a caller cannot probe for the existence
     * of another passenger's booking.
     */
    @Transactional(readOnly = true)
    public Optional<JourneyContext> getContext(String callerUserId, String journeyId) {
        Resolution resolution = resolveJourney(callerUserId, journeyId);
        return resolution.status() == ResolutionStatus.FOUND
                ? Optional.of(resolution.context())
                : Optional.empty();
    }

    private JourneyContext toContext(BookingServiceClient.JourneySummary journey, Instant now) {
        // Booking status comes from booking-service, which owns it.
        Fact<String> status = journey.status() != null
                ? Fact.of(journey.status(), "booking-service", null, now)
                : Fact.unavailable("booking-service", now);

        // No disruption source is wired yet. Reporting an unavailable fact is honest; a fabricated
        // "no disruption" would tell a passenger their journey is fine when nothing verified that.
        Fact<JourneyContext.DisruptionFact> disruption =
                Fact.unavailable("disruption-engine", now);

        return new JourneyContext(
                journey.id(),
                journey.trainNumber(),
                journey.trainName(),
                journey.originStationCode(),
                journey.destinationStationCode(),
                journey.travelDate(),
                journey.travelClass(),
                status,
                disruption,
                now);
    }

    /**
     * A journey is "active" when it has not been cancelled or completed.
     * <p>
     * Deliberately status-based rather than date-based: a booking can be cancelled while still in the
     * future, and describing a cancelled trip as upcoming would be wrong.
     */
    private static boolean isActive(BookingServiceClient.JourneySummary journey) {
        String status = journey.status();
        if (status == null || status.isBlank()) {
            return false;
        }
        String normalized = status.trim().toUpperCase(java.util.Locale.ROOT);
        return !normalized.contains("CANCEL") && !normalized.contains("COMPLET");
    }

    /** Outcome status of a resolution. */
    public enum ResolutionStatus {
        /** Exactly one journey was resolved. */
        FOUND,
        /** Several active journeys exist and the request did not identify one. */
        AMBIGUOUS,
        /** No matching journey exists for this caller. */
        NOT_FOUND,
        /** The caller is not authenticated. */
        DENIED,
        /** The source could not be reached. */
        UNAVAILABLE
    }

    /** One candidate when resolution is ambiguous. */
    public record JourneyOption(String journeyId, String trainNumber, String trainName,
                                String origin, String destination, String travelDate) {
    }

    /** The result of resolving a journey. */
    public record Resolution(ResolutionStatus status, JourneyContext context,
                             List<JourneyOption> options, String message) {

        static Resolution found(JourneyContext context) {
            return new Resolution(ResolutionStatus.FOUND, context, List.of(), null);
        }

        static Resolution ambiguous(List<JourneyOption> options) {
            return new Resolution(ResolutionStatus.AMBIGUOUS, null, options,
                    "You have more than one upcoming journey. Which one would you like details for?");
        }

        static Resolution notFound(String message) {
            return new Resolution(ResolutionStatus.NOT_FOUND, null, List.of(), message);
        }

        static Resolution denied(String message) {
            return new Resolution(ResolutionStatus.DENIED, null, List.of(), message);
        }

        static Resolution unavailable(String message) {
            return new Resolution(ResolutionStatus.UNAVAILABLE, null, List.of(), message);
        }
    }
}
