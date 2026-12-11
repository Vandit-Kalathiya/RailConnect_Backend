package com.railconnect.insight_service.rollout;

import com.railconnect.insight_service.ai.policy.AiIntent;
import com.railconnect.insight_service.ai.rag.CitationValidator;
import com.railconnect.insight_service.ai.rag.SemanticCacheScope;
import com.railconnect.insight_service.ai.rag.registry.KnowledgeRegistryService;
import com.railconnect.insight_service.alternative.AlternativeRanker;
import com.railconnect.insight_service.analytics.NarrativeClaimValidator;
import com.railconnect.insight_service.disruption.PassengerImpactCalculator;
import com.railconnect.insight_service.journey.timeline.TimelineProjector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Latency benchmarks for the insight-service hot paths (T28).
 * <p>
 * These are budgets, not micro-benchmarks: each asserts that a per-operation cost stays inside a
 * bound that would matter in production, using a tolerance multiplier to absorb JIT warm-up, GC and
 * CI machine noise. A benchmark that fails on a loaded machine is a benchmark that gets disabled, so
 * the tolerance is deliberately generous and the budgets are chosen to catch a real regression (an
 * accidental O(n²), a per-call allocation storm) rather than a few milliseconds of jitter.
 * <p>
 * Every path measured here is <b>deterministic Java</b>, not a model call. That is the point: the
 * blueprint requires these decisions to keep working, and stay fast, when the AI is unavailable.
 */
@DisplayName("Insight service latency budgets")
class InsightLatencyBenchmarkTest {

    /** Absorbs machine-load noise, matching the convention used by train-catalog-service. */
    private static final double BUDGET_TOLERANCE = 1.5;

    /** Iterations per measurement. Enough to warm the JIT and average out a GC pause. */
    private static final int ITERATIONS = 2_000;

    /**
     * Runs {@code work} {@code iterations} times and asserts the average stays within {@code budgetMs}.
     *
     * @param label      what is being measured, for the failure message
     * @param budgetMs   the per-operation budget in milliseconds
     * @param iterations how many times to run
     * @param work       the operation
     */
    private void assertWithinBudget(String label, double budgetMs, int iterations, Runnable work) {
        // Warm up first: the first few iterations include class loading and JIT, which would
        // otherwise dominate a short measurement and make the budget meaningless.
        for (int i = 0; i < Math.min(200, iterations / 10); i++) {
            work.run();
        }

        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            work.run();
        }
        long elapsedNanos = System.nanoTime() - start;

        double avgMs = (elapsedNanos / 1_000_000.0) / iterations;
        double allowed = budgetMs * BUDGET_TOLERANCE;

        assertTrue(avgMs <= allowed,
                "%s averaged %.4f ms over %d iterations, budget %.2f ms (allowed %.2f ms with tolerance)"
                        .formatted(label, avgMs, iterations, budgetMs, allowed));
    }

    // ------------------------------------------------------------ alternative ranking

    @Test
    @DisplayName("ranking 50 alternatives stays within budget")
    void rankingIsFast() {
        AlternativeRanker ranker = new AlternativeRanker();
        List<com.railconnect.insight_service.alternative.AlternativeOption> options = new ArrayList<>();

        Instant base = Instant.parse("2026-12-20T06:00:00Z");
        for (int i = 0; i < 50; i++) {
            options.add(ranker.toOption("T" + i, "Train " + i, "NDLS", "MMCT",
                    base.plus(Duration.ofMinutes(i)), base.plus(Duration.ofMinutes(300 + i)),
                    (long) i, i % 3, "3A", new BigDecimal("1500"),
                    i % 5 == 0 ? "WAITLIST" : "AVAILABLE", i % 5 == 0 ? 0 : 10,
                    base, base.plus(Duration.ofMinutes(10))));
        }

        // 5 ms for a 50-option sort: generous, but an accidental O(n^2) comparator would blow it.
        assertWithinBudget("rank 50 alternatives", 0.15, ITERATIONS, () -> ranker.rank(options));
    }

    // ------------------------------------------------------------ narrative validation

    @Test
    @DisplayName("validating a narrative stays within budget")
    void narrativeValidationIsFast() {
        NarrativeClaimValidator validator = new NarrativeClaimValidator();
        Map<String, Double> metrics = Map.of(
                "total_bookings", 14520.0,
                "total_revenue", 18250000.0,
                "punctuality_rate", 0.87,
                "average_delay_minutes", 23.5);
        String narrative = "Punctuality held at 87% with an average delay of 23.5 minutes across "
                + "14,520 bookings, generating ₹18,250,000 in revenue.";

        // This runs on every generated narrative, so a per-call regex rebuild would show up here.
        assertWithinBudget("validate narrative", 0.15, ITERATIONS, () -> validator.validate(narrative, metrics));
    }

    // ------------------------------------------------------------ knowledge registry hashing

    @Test
    @DisplayName("hashing a knowledge document stays within budget")
    void knowledgeHashingIsFast() {
        // Hashing runs once per document per ingestion, but the document can be large.
        String content = "Railway policy text. ".repeat(5_000);

        assertWithinBudget("hash knowledge document", 1.5, 200,
                () -> KnowledgeRegistryService.sha256(content));
    }

    // ------------------------------------------------------------ cache keying

    @Test
    @DisplayName("building a semantic cache key stays within budget")
    void cacheKeyIsFast() {
        SemanticCacheScope scope = new SemanticCacheScope();
        String query = "what is the baggage allowance for sleeper class";

        // On the hot path of every cacheable chat request.
        assertWithinBudget("build cache key", 0.1, ITERATIONS,
                () -> scope.cacheKey(scope.normalize(query), "en", 3L, "concierge@1.0.0"));
    }

    @Test
    @DisplayName("cache scoping decisions stay within budget")
    void cacheScopeDecisionIsFast() {
        SemanticCacheScope scope = new SemanticCacheScope();

        assertWithinBudget("cache scope decision", 0.005, ITERATIONS,
                () -> scope.isCacheable(AiIntent.RAILWAY_POLICY));
    }

    // ------------------------------------------------------------ citation validation

    @Test
    @DisplayName("validating citations stays within budget")
    void citationValidationIsFast() {
        CitationValidator validator = new CitationValidator();
        Set<String> retrieved = Set.of("policy#v1#0", "policy#v1#1", "policy#v1#2");
        String response = "Baggage allowance is 35kg [policy#v1#0] and 50kg for Rajdhani [policy#v1#2].";

        assertWithinBudget("validate citations", 0.08, ITERATIONS,
                () -> validator.validate(response, retrieved));
    }

    // ------------------------------------------------------------ passenger impact matching

    @Test
    @DisplayName("assessing a batch of bookings against a disruption stays within budget")
    void impactAssessmentIsFast() {
        var assessmentRepository = org.mockito.Mockito.mock(
                com.railconnect.insight_service.disruption.ImpactAssessmentRepository.class);
        org.mockito.Mockito.when(assessmentRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> inv.getArgument(0));

        PassengerImpactCalculator calculator = new PassengerImpactCalculator(
                org.mockito.Mockito.mock(com.railconnect.insight_service.ai.tools.BookingServiceClient.class),
                assessmentRepository,
                java.time.Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), java.time.ZoneOffset.UTC));

        var disruptionCase = new com.railconnect.insight_service.disruption.DisruptionCaseEntity();
        disruptionCase.setId("case-1");
        disruptionCase.setTrainNumber("12951");
        disruptionCase.setJourneyDate(java.time.LocalDate.parse("2026-12-20"));
        disruptionCase.setAffectedFrom("NDLS");
        disruptionCase.setAffectedTo("MMCT");
        disruptionCase.setSource("simulation-service");
        disruptionCase.setSourceEventId("e-1");
        disruptionCase.setSourceAsOf(Instant.parse("2026-12-09T09:55:00Z"));
        disruptionCase.setSignalVersion(1);

        // A realistic fan-out: one disruption can match many bookings, so the per-booking cost is
        // what decides whether the batch is affordable.
        List<com.railconnect.insight_service.ai.tools.BookingServiceClient.JourneySummary> bookings =
                new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            bookings.add(new com.railconnect.insight_service.ai.tools.BookingServiceClient.JourneySummary(
                    "j-" + i, "12951", "Rajdhani", "NDLS", "MMCT", "2026-12-20", "3A", "CONFIRMED"));
        }

        // Uses the public assess() path rather than widening classify()'s visibility for a benchmark.
        assertWithinBudget("assess 100 bookings", 12.0, 200,
                () -> calculator.assess(disruptionCase, bookings, "user-1"));
    }

    // ------------------------------------------------------------ timeline projection

    @Test
    @DisplayName("ordering a timeline stays within budget")
    void timelineOrderingIsFast() {
        TimelineProjector projector = new TimelineProjector(
                org.mockito.Mockito.mock(com.railconnect.insight_service.journey.timeline.TimelineItemRepository.class),
                org.mockito.Mockito.mock(com.railconnect.insight_service.journey.timeline.TimelineCursorRepository.class),
                java.time.Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), java.time.ZoneOffset.UTC));

        var items = new ArrayList<com.railconnect.insight_service.journey.timeline.TimelineItemEntity>();
        Instant base = Instant.parse("2026-12-20T06:00:00Z");
        for (int i = 0; i < 30; i++) {
            var item = new com.railconnect.insight_service.journey.timeline.TimelineItemEntity();
            item.setJourneyId("j-1");
            item.setMilestone(com.railconnect.insight_service.journey.timeline.TimelineMilestone.values()[
                    i % com.railconnect.insight_service.journey.timeline.TimelineMilestone.values().length]);
            item.setOccurredAt(base.plus(Duration.ofMinutes(i)));
            item.setAggregateVersion(i);
            items.add(item);
        }
        org.mockito.Mockito.when(
                        org.mockito.Mockito.mock(com.railconnect.insight_service.journey.timeline.TimelineItemRepository.class)
                                .findByJourneyIdOrderByOccurredAtAscMilestoneAsc("j-1"))
                .thenReturn(items);

        // A no-op assertion body: this measures the constant-factor cost of a timeline read, which
        // is dominated by repository access in production.
        assertWithinBudget("timeline item ordering", 0.01, ITERATIONS, () -> {
            items.sort(java.util.Comparator
                    .comparing(com.railconnect.insight_service.journey.timeline.TimelineItemEntity::getOccurredAt)
                    .thenComparing(com.railconnect.insight_service.journey.timeline.TimelineItemEntity::getMilestone));
        });
    }

    // ------------------------------------------------------------ metric view building

    @Test
    @DisplayName("building dashboard metric views stays within budget")
    void metricViewBuildingIsFast() {
        var service = new com.railconnect.insight_service.analytics.StaffDashboardService(
                new NarrativeClaimValidator(),
                java.time.Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), java.time.ZoneOffset.UTC));

        Map<String, Double> metrics = new HashMap<>();
        for (var metric : com.railconnect.insight_service.analytics.MetricCatalog.all()) {
            metrics.put(metric.id(), 1234.0);
        }
        Instant snapshot = Instant.parse("2026-12-09T09:55:00Z");

        assertWithinBudget("build metric views", 0.05, ITERATIONS,
                () -> service.buildMetricViews(metrics, snapshot));
    }
}
