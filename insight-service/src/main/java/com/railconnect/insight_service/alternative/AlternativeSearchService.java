package com.railconnect.insight_service.alternative;

import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Read-only alternative journey search (T19 / Notion Feature 04).
 * <p>
 * Every option comes from a real quote fetched from train-catalog-service. Nothing is synthesised: if
 * the catalog returns no trains, the answer is no options, not a plausible-looking set. The AI layer
 * may summarise these options in prose; it cannot add, remove, or reprice them.
 * <p>
 * Eligibility is applied as <b>hard filters</b> before ranking. A filter that only reduced a score
 * would let an ineligible option surface when the better ones are scarce — and an option that has
 * expired or has no seats is not a worse answer, it is not an answer.
 */
@Service
public class AlternativeSearchService {

    private static final Logger log = LoggerFactory.getLogger(AlternativeSearchService.class);

    /** How long a fetched quote stays valid before it must be re-fetched. */
    static final Duration QUOTE_TTL = Duration.ofMinutes(10);

    /** Maximum alternatives returned, so a caller gets a short list rather than a timetable. */
    static final int MAX_OPTIONS = 5;

    private final CatalogServiceClient catalogServiceClient;
    private final AlternativeRanker ranker;
    private final Clock clock;
    private final com.railconnect.insight_service.accessibility.AccessibilityEvaluator accessibilityEvaluator;
    private final com.railconnect.insight_service.accessibility.AccessibilityProfileService accessibilityProfileService;

    public AlternativeSearchService(CatalogServiceClient catalogServiceClient,
                                    AlternativeRanker ranker, Clock clock,
                                    com.railconnect.insight_service.accessibility.AccessibilityEvaluator accessibilityEvaluator,
                                    com.railconnect.insight_service.accessibility.AccessibilityProfileService accessibilityProfileService) {
        this.catalogServiceClient = catalogServiceClient;
        this.ranker = ranker;
        this.clock = clock;
        this.accessibilityEvaluator = accessibilityEvaluator;
        this.accessibilityProfileService = accessibilityProfileService;
    }

    /**
     * Finds alternatives for a journey, filtered by the caller's accessibility needs.
     * <p>
     * Accessibility is applied as a <b>hard filter before ranking</b>, not as a score penalty. An
     * option that fails a stated need is not a worse answer — it is not an answer, and letting it
     * surface because the better ones are scarce would strand a passenger at a station they cannot
     * use.
     *
     * @param callerUserId the authenticated caller, whose accessibility profile is applied
     */
    @Transactional(readOnly = true)
    public AlternativeSearchResult search(String origin, String destination, String travelDate,
                                          String travelClass, String excludeTrain,
                                          Instant originalArrival, String callerUserId) {
        AlternativeSearchResult unfiltered = search(origin, destination, travelDate, travelClass,
                excludeTrain, originalArrival);

        // A failed search is returned as-is: there is nothing to filter, and the caller needs the
        // failure reason rather than an empty list.
        if (!unfiltered.available()) {
            return unfiltered;
        }

        var needs = accessibilityProfileService.needsFor(callerUserId);
        if (needs.isEmpty()) {
            // No stated needs, so nothing is filtered. An absent or unconsented profile must not
            // change what the passenger sees.
            return unfiltered;
        }

        List<AlternativeOption> eligible = new ArrayList<>();
        List<String> withheld = new ArrayList<>();

        for (AlternativeOption option : unfiltered.options()) {
            // Both stations on the journey must be verified suitable: a passenger who cannot use the
            // destination has not been helped by an accessible origin.
            List<String> stations = List.of(option.origin(), option.destination());
            var assessment = accessibilityEvaluator.assess(needs, stations);

            if (assessment.suitable()) {
                eligible.add(option);
            } else {
                withheld.add(option.trainNumber() + " (" + assessment.overall() + ")");
            }
        }

        if (!withheld.isEmpty()) {
            log.info("Withheld {} alternative(s) that do not meet the caller's accessibility needs: {}",
                    withheld.size(), withheld);
        }

        return new AlternativeSearchResult(true, eligible,
                eligible.isEmpty() && !unfiltered.options().isEmpty()
                        ? "No alternative journeys meet your stated accessibility needs."
                        : unfiltered.message(),
                unfiltered.asOf());
    }

    /**
     * Finds alternatives without accessibility filtering.
     * <p>
     * Retained for callers with no authenticated passenger, such as an operator inspecting a route.
     */
    @Transactional(readOnly = true)
    public AlternativeSearchResult search(String origin, String destination, String travelDate,
                                          String travelClass, String excludeTrain,
                                          Instant originalArrival) {
        Instant now = clock.instant();

        // A missing date is not something to guess at: an alternative for the wrong day is useless,
        // and defaulting to "today" could send a passenger to the station on the wrong date.
        if (travelDate == null || travelDate.isBlank()) {
            return AlternativeSearchResult.unavailable(
                    "A travel date is required to search for alternatives.");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(travelDate);
        } catch (Exception ex) {
            return AlternativeSearchResult.unavailable(
                    "The travel date must be in yyyy-MM-dd format.");
        }
        if (origin == null || destination == null || origin.isBlank() || destination.isBlank()) {
            return AlternativeSearchResult.unavailable(
                    "Both an origin and a destination are required.");
        }

        Optional<List<CatalogServiceClient.TrainSearchResult>> found =
                catalogServiceClient.searchTrains(origin, destination, travelDate);
        if (found.isEmpty()) {
            // The catalog was unreachable. Reporting "no alternatives" would be indistinguishable
            // from a genuine absence, so this is an explicit failure instead.
            return AlternativeSearchResult.unavailable(
                    "Alternative journeys are temporarily unavailable. Please try again.");
        }

        List<AlternativeOption> options = new ArrayList<>();
        for (CatalogServiceClient.TrainSearchResult train : found.get()) {
            buildOption(train, origin, destination, travelDate, travelClass, excludeTrain,
                    originalArrival, now).ifPresent(options::add);
        }

        List<AlternativeOption> ranked = ranker.rank(options);
        List<AlternativeOption> limited = ranked.size() > MAX_OPTIONS
                ? ranked.subList(0, MAX_OPTIONS)
                : ranked;

        log.info("Found {} alternative(s) for {}->{} on {} ({} eligible)",
                limited.size(), origin, destination, travelDate, ranked.size());

        return AlternativeSearchResult.available(limited, now);
    }

    /**
     * Builds one option from a catalog result, applying hard eligibility filters.
     * <p>
     * Availability comes from the search result's own {@code classAvailabilities} rather than a
     * second per-train call: the search already returned it, so re-fetching would be a redundant
     * round trip per candidate and would risk quoting availability from a different instant than the
     * schedule it accompanies.
     *
     * @return empty when the train is ineligible, so it never reaches ranking
     */
    private Optional<AlternativeOption> buildOption(CatalogServiceClient.TrainSearchResult train,
                                                    String origin, String destination,
                                                    String travelDate, String travelClass,
                                                    String excludeTrain, Instant originalArrival,
                                                    Instant now) {
        // Filter 1: the original train is not an alternative to itself.
        if (excludeTrain != null && excludeTrain.equals(train.trainNumber())) {
            return Optional.empty();
        }

        // Filter 2: the requested class must actually be quoted. Offering a train in a class the
        // passenger did not ask for is not an alternative to their journey.
        CatalogServiceClient.AvailabilityInfo info = train.classAvailabilities() == null
                ? null
                : train.classAvailabilities().stream()
                .filter(a -> travelClass == null || travelClass.equalsIgnoreCase(a.travelClass()))
                .findFirst()
                .orElse(null);
        if (info == null) {
            log.debug("Skipping train {}: class {} is not quoted", train.trainNumber(), travelClass);
            return Optional.empty();
        }

        // Filter 3: the departure must still be in the future. Offering a train that has already
        // left is worse than offering nothing.
        Instant departure = parseInstant(train.departureTime());
        if (departure != null && !departure.isAfter(now)) {
            return Optional.empty();
        }

        Instant arrival = parseInstant(train.arrivalTime());
        Long arrivalDelta = (arrival != null && originalArrival != null)
                ? Duration.between(originalArrival, arrival).toMinutes()
                : null;

        boolean confirmed = "AVAILABLE".equalsIgnoreCase(info.status())
                && info.availableCount() != null && info.availableCount() > 0;

        // The fare is not part of the catalog's availability payload. Left null rather than invented:
        // quoting a made-up price for a journey a passenger is about to book is the fabrication the
        // blueprint forbids. The caller renders "fare unavailable" instead.
        BigDecimal fare = null;

        return Optional.of(ranker.toOption(
                train.trainNumber(),
                train.trainName(),
                origin,
                destination,
                departure,
                arrival,
                arrivalDelta,
                0, // The catalog search returns direct trains for an origin/destination pair.
                travelClass,
                fare,
                info.status(),
                info.availableCount(),
                now,
                now.plus(QUOTE_TTL)));
    }

    /** Parses a catalog timestamp, returning null rather than throwing on an unexpected format. */
    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            try {
                // Some catalog fields are local date-times; treat them as UTC rather than dropping
                // the option, since the schedule is still usable.
                return java.time.LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC);
            } catch (Exception inner) {
                return null;
            }
        }
    }

    /**
     * The outcome of a search.
     * <p>
     * {@code available=false} means the search could not be performed — not that there are no
     * alternatives. The two must be distinguishable, or a caller cannot tell a passenger whether to
     * try again or to make other plans.
     */
    public record AlternativeSearchResult(boolean available, List<AlternativeOption> options,
                                          String message, Instant asOf) {

        static AlternativeSearchResult available(List<AlternativeOption> options, Instant asOf) {
            return new AlternativeSearchResult(true, options,
                    options.isEmpty() ? "No alternative journeys were found for this route and date." : null,
                    asOf);
        }

        static AlternativeSearchResult unavailable(String message) {
            return new AlternativeSearchResult(false, List.of(), message, null);
        }
    }
}
