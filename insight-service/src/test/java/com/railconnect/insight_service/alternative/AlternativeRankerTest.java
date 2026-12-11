package com.railconnect.insight_service.alternative;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies deterministic ranking of alternative journeys.
 * <p>
 * The property under test: ranking is a pure function of the options' own fields, so the same inputs
 * always produce the same order. Which alternative a passenger is shown has money and travel
 * consequences, so it is decided here by a fixed comparator — never by a model, whose ordering would
 * vary between calls and could not be tested.
 */
@DisplayName("Alternative ranking")
class AlternativeRankerTest {

    private final AlternativeRanker ranker = new AlternativeRanker();

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private AlternativeOption option(String trainNumber, long durationMinutes, long arrivalDeltaMinutes,
                                     int transfers, boolean confirmed, String fare) {
        Instant departure = NOW.plus(Duration.ofHours(2));
        Instant arrival = departure.plus(Duration.ofMinutes(durationMinutes));
        return ranker.toOption(trainNumber, "Train " + trainNumber, "NDLS", "MMCT",
                departure, arrival, arrivalDeltaMinutes, transfers, "3A",
                fare != null ? new BigDecimal(fare) : null,
                confirmed ? "AVAILABLE" : "WAITLIST",
                confirmed ? 12 : 0,
                NOW, NOW.plus(Duration.ofMinutes(10)));
    }

    // ------------------------------------------------------------ determinism

    @Test
    @DisplayName("the same options always rank in the same order")
    void rankingIsDeterministic() {
        List<AlternativeOption> options = List.of(
                option("12002", 300, 30, 0, true, "1500"),
                option("12951", 280, 10, 0, true, "1800"),
                option("12009", 280, 10, 0, true, "1800"));

        List<String> first = ranker.rank(options).stream().map(AlternativeOption::trainNumber).toList();
        // Shuffle by reversing and re-ranking: the order must be identical.
        List<String> second = ranker.rank(options.reversed()).stream()
                .map(AlternativeOption::trainNumber).toList();

        assertEquals(first, second, "ranking must not depend on input order");
    }

    @Test
    @DisplayName("a shorter journey outranks a longer one")
    void shorterJourneyWins() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("SLOW", 400, 0, 0, true, "1000"),
                option("FAST", 200, 0, 0, true, "1000")));

        assertEquals("FAST", ranked.get(0).trainNumber());
    }

    @Test
    @DisplayName("an earlier arrival outranks a later one at equal duration")
    void earlierArrivalWins() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("LATE", 200, 60, 0, true, "1000"),
                option("EARLY", 200, 0, 0, true, "1000")));

        assertEquals("EARLY", ranked.get(0).trainNumber());
    }

    @Test
    @DisplayName("a direct train outranks one with a change at equal duration")
    void directOutranksTransfer() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("CHANGE", 200, 0, 1, true, "1000"),
                option("DIRECT", 200, 0, 0, true, "1000")));

        assertEquals("DIRECT", ranked.get(0).trainNumber());
    }

    @Test
    @DisplayName("a confirmed seat outranks a waitlisted one at equal duration")
    void confirmedOutranksWaitlist() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("WL", 200, 0, 0, false, "1000"),
                option("CNF", 200, 0, 0, true, "1000")));

        assertEquals("CNF", ranked.get(0).trainNumber());
    }

    @Test
    @DisplayName("equal-scoring options are separated by fare")
    void equalScoresBreakByFare() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("PRICEY", 200, 0, 0, true, "2500"),
                option("CHEAP", 200, 0, 0, true, "1200")));

        assertEquals("CHEAP", ranked.get(0).trainNumber());
    }

    // ------------------------------------------------------------ total order

    @Test
    @DisplayName("ranking is a total order, so no two options tie")
    void rankingIsATotalOrder() {
        // Identical in every scored dimension; only the train number differs.
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("99999", 200, 0, 0, true, "1000"),
                option("11111", 200, 0, 0, true, "1000")));

        // Without a final tie-break the order could differ between calls, making the result
        // impossible to test and confusing to a passenger who sees it change.
        assertEquals("11111", ranked.get(0).trainNumber());
        assertEquals("99999", ranked.get(1).trainNumber());
    }

    @Test
    @DisplayName("an unknown fare sorts below a known one rather than being treated as free")
    void unknownFareSortsLast() {
        List<AlternativeOption> ranked = ranker.rank(List.of(
                option("NOFARE", 200, 0, 0, true, null),
                option("HASFARE", 200, 0, 0, true, "99999")));

        // A null fare must not compare as zero, which would make an unpriced option look cheapest.
        assertEquals("HASFARE", ranked.get(0).trainNumber());
    }

    // ------------------------------------------------------------ score and explanation

    @Test
    @DisplayName("an unconfirmed seat carries a penalty")
    void unconfirmedIsPenalised() {
        double confirmed = ranker.score(Duration.ofMinutes(200), 0L, 0, true, BigDecimal.TEN);
        double unconfirmed = ranker.score(Duration.ofMinutes(200), 0L, 0, false, BigDecimal.TEN);

        assertTrue(unconfirmed > confirmed);
        assertEquals(AlternativeRanker.WEIGHT_UNCONFIRMED_PENALTY, unconfirmed - confirmed, 0.001);
    }

    @Test
    @DisplayName("a transfer carries a penalty")
    void transferIsPenalised() {
        double direct = ranker.score(Duration.ofMinutes(200), 0L, 0, true, BigDecimal.TEN);
        double oneChange = ranker.score(Duration.ofMinutes(200), 0L, 1, true, BigDecimal.TEN);

        assertEquals(AlternativeRanker.WEIGHT_TRANSFER_PENALTY, oneChange - direct, 0.001);
    }

    @Test
    @DisplayName("the score is a pure function of its inputs")
    void scoreIsPure() {
        double a = ranker.score(Duration.ofMinutes(200), 10L, 0, true, BigDecimal.TEN);
        double b = ranker.score(Duration.ofMinutes(200), 10L, 0, true, BigDecimal.TEN);

        assertEquals(a, b, 0.0);
    }

    @Test
    @DisplayName("every option explains its own ranking")
    void optionsExplainTheirRanking() {
        AlternativeOption option = option("12002", 300, 30, 0, true, "1500");

        assertFalse(option.rankReasons().isEmpty(),
                "a passenger should see why one option outranks another, not just a number");
        assertTrue(option.rankReasons().stream().anyMatch(r -> r.contains("300 min")));
        assertTrue(option.rankReasons().stream().anyMatch(r -> r.contains("direct")));
    }

    @Test
    @DisplayName("the explanation states a later and an earlier arrival differently")
    void explanationDistinguishesEarlierAndLater() {
        assertTrue(option("A", 200, 45, 0, true, "1000").rankReasons().stream()
                .anyMatch(r -> r.contains("45 min later")));
        assertTrue(option("B", 200, -45, 0, true, "1000").rankReasons().stream()
                .anyMatch(r -> r.contains("45 min earlier")));
    }

    // ------------------------------------------------------------ expiry

    @Test
    @DisplayName("a quote reports itself expired once past its validity")
    void quoteExpiryIsReported() {
        AlternativeOption fresh = option("12002", 200, 0, 0, true, "1000");

        assertFalse(fresh.isExpiredAt(NOW));
        // Past the TTL: a fare or seat count observed then must not be presented as current.
        assertTrue(fresh.isExpiredAt(NOW.plus(Duration.ofHours(1))));
    }

    @Test
    @DisplayName("a confirmed option is recognised from its status or its seat count")
    void confirmedIsRecognised() {
        assertTrue(option("A", 200, 0, 0, true, "1000").isConfirmed());

        AlternativeOption bySeats = ranker.toOption("B", "Train B", "NDLS", "MMCT",
                NOW, NOW.plus(Duration.ofHours(3)), 0L, 0, "3A", BigDecimal.TEN,
                "RAC", 5, NOW, NOW.plus(Duration.ofMinutes(10)));
        assertTrue(bySeats.isConfirmed(), "a positive seat count means confirmed");

        AlternativeOption neither = ranker.toOption("C", "Train C", "NDLS", "MMCT",
                NOW, NOW.plus(Duration.ofHours(3)), 0L, 0, "3A", BigDecimal.TEN,
                "WAITLIST", 0, NOW, NOW.plus(Duration.ofMinutes(10)));
        assertFalse(neither.isConfirmed());
    }

    @Test
    @DisplayName("ranking an empty list yields an empty list")
    void emptyInputYieldsEmptyOutput() {
        assertTrue(ranker.rank(List.of()).isEmpty());
    }
}
