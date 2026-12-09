package com.railconnect.insight_service.disruption;

import com.railconnect.insight_service.ai.tools.BookingServiceClient;
import com.railconnect.insight_service.engagement.trigger.Severity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Verifies the disruption case engine: deduplication, monotonic ordering, freshness handling, and
 * segment-scoped passenger matching.
 * <p>
 * The regression these tests exist for: passenger matching keyed on train number alone, so a delay
 * today notified every passenger who had ever booked that train.
 */
@ExtendWith(MockitoExtension.class)
class DisruptionCaseServiceTest {

    @Mock
    private DisruptionCaseRepository caseRepository;
    @Mock
    private QuarantinedSignalRepository quarantineRepository;
    @Mock
    private ImpactAssessmentRepository assessmentRepository;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-09");

    private Clock clock;
    private DisruptionCaseService service;
    private PassengerImpactCalculator calculator;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new DisruptionCaseService(caseRepository, quarantineRepository, clock);
        calculator = new PassengerImpactCalculator(
                org.mockito.Mockito.mock(BookingServiceClient.class), assessmentRepository, clock);
        lenient().when(caseRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(assessmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private OperationalSignal signal(String eventId, DisruptionCaseType type, Integer delayMinutes,
                                     String from, String to, Instant observedAt, long version) {
        return new OperationalSignal(eventId, "12951", TODAY, type, delayMinutes, from, to,
                observedAt, "simulation-service", version);
    }

    private DisruptionCaseEntity aCase(DisruptionCaseType type, Integer delayMinutes,
                                       String from, String to, Instant sourceAsOf) {
        DisruptionCaseEntity c = new DisruptionCaseEntity();
        c.setId("case-1");
        c.setTrainNumber("12951");
        c.setJourneyDate(TODAY);
        c.setCaseType(type);
        c.setDelayMinutes(delayMinutes);
        c.setAffectedFrom(from);
        c.setAffectedTo(to);
        c.setStatus(DisruptionStatus.OPEN);
        c.setSeverity(Severity.TIME_SENSITIVE);
        c.setSource("simulation-service");
        c.setSourceEventId("e-1");
        c.setSourceAsOf(sourceAsOf);
        c.setSignalVersion(1);
        return c;
    }

    private BookingServiceClient.JourneySummary booking(String id, String train, String date,
                                                        String origin, String destination) {
        return new BookingServiceClient.JourneySummary(id, train, "Rajdhani",
                origin, destination, date, "3A", "CONFIRMED");
    }

    // ------------------------------------------------------------ deduplication

    @Test
    void anExactRedeliveryIsIgnored() {
        // Kafka delivers at least once, so the same observation arriving twice is normal.
        var existing = signal("e-1", DisruptionCaseType.DELAY, 45, null, null, NOW, 1);
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(
                        org.mockito.ArgumentMatchers.eq("e-1"), any(), any()))
                .thenReturn(Optional.of(new DisruptionCaseEntity()));

        assertTrue(service.recordSignal(existing).isEmpty());
        verify(caseRepository, never()).save(any());
    }

    @Test
    void aNewObservationOfTheSameTrainAtALaterTimeIsNotADuplicate() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        // A genuinely new observation: same train, different delay and time.
        var later = signal("e-2", DisruptionCaseType.DELAY, 70, null, null,
                NOW.plus(Duration.ofMinutes(10)), 2);

        assertTrue(service.recordSignal(later).isPresent(),
                "a new observation must raise a case, not be mistaken for a redelivery");
    }

    @Test
    void thePayloadHashIgnoresTheSourceEventIdAndObservationTime() {
        // The hash covers the semantic payload only, so it is stable across redelivery while still
        // distinguishing a changed delay.
        var a = signal("e-1", DisruptionCaseType.DELAY, 45, "NDLS", "MMCT", NOW, 1);
        var b = signal("e-1", DisruptionCaseType.DELAY, 45, "NDLS", "MMCT", NOW.plusSeconds(30), 1);
        var c = signal("e-1", DisruptionCaseType.DELAY, 90, "NDLS", "MMCT", NOW, 1);

        assertEquals(a.payloadHash(), b.payloadHash());
        assertFalse(a.payloadHash().equals(c.payloadHash()),
                "a changed delay is a different observation");
    }

    // ------------------------------------------------------------ validation and quarantine

    @Test
    void aSignalWithNoTrainNumberIsQuarantinedNotDiscarded() {
        var malformed = new OperationalSignal("e-3", null, TODAY, DisruptionCaseType.DELAY, 30,
                null, null, NOW, "simulation-service", 1);

        assertTrue(service.recordSignal(malformed).isEmpty());
        // Quarantined so a malformed producer is discoverable rather than silently reducing coverage.
        verify(quarantineRepository).save(any());
        verify(caseRepository, never()).save(any());
    }

    @Test
    void aDelaySignalWithNoDurationIsQuarantined() {
        var malformed = signal("e-4", DisruptionCaseType.DELAY, null, null, null, NOW, 1);

        assertTrue(service.recordSignal(malformed).isEmpty());
        verify(quarantineRepository).save(any());
    }

    @Test
    void aNullSignalIsIgnored() {
        assertTrue(service.recordSignal(null).isEmpty());
    }

    // ------------------------------------------------------------ status and freshness

    @Test
    void aLongDelayOpensACase() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        var saved = service.recordSignal(
                signal("e-5", DisruptionCaseType.DELAY, 45, null, null, NOW, 1)).orElseThrow();

        assertEquals(DisruptionStatus.OPEN, saved.getStatus(),
                "45 minutes is past the 20-minute threshold, so the case is opened");
        // A 45-minute delay is a real disruption but not the severe tier, which starts at 60.
        assertEquals(Severity.STANDARD, saved.getSeverity());
    }

    @Test
    void aSevereDelayIsTimeSensitive() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        var saved = service.recordSignal(
                signal("e-5b", DisruptionCaseType.DELAY, 75, null, null, NOW, 1)).orElseThrow();

        assertEquals(DisruptionStatus.OPEN, saved.getStatus());
        assertEquals(Severity.TIME_SENSITIVE, saved.getSeverity());
    }

    @Test
    void aMinorDelayIsMonitoredRatherThanOpened() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        var saved = service.recordSignal(
                signal("e-6", DisruptionCaseType.DELAY, 5, null, null, NOW, 1)).orElseThrow();

        // Alerting passengers for a minor delay that may resolve would be noise.
        assertEquals(DisruptionStatus.MONITORING, saved.getStatus());
    }

    @Test
    void aStaleObservationIsRecordedAsUnknown() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        // Observed two hours ago: received, but not a description of the present.
        var saved = service.recordSignal(signal("e-7", DisruptionCaseType.DELAY, 45, null, null,
                NOW.minus(Duration.ofHours(2)), 1)).orElseThrow();

        assertEquals(DisruptionStatus.UNKNOWN, saved.getStatus(),
                "a stale reading must not be presented as a current disruption");
    }

    @Test
    void aCancellationIsAlwaysTimeSensitiveAndOpen() {
        lenient().when(caseRepository.findBySourceEventIdAndPayloadHashAndObservedAt(any(), any(), any()))
                .thenReturn(Optional.empty());

        var saved = service.recordSignal(
                signal("e-8", DisruptionCaseType.CANCELLATION, null, null, null, NOW, 1)).orElseThrow();

        assertEquals(DisruptionStatus.OPEN, saved.getStatus());
        assertEquals(Severity.TIME_SENSITIVE, saved.getSeverity());
    }

    @Test
    void sourceFreshnessIsJudgedAgainstTheConfiguredWindow() {
        assertTrue(service.isSourceFresh(NOW.minus(Duration.ofMinutes(5))));
        assertFalse(service.isSourceFresh(NOW.minus(Duration.ofMinutes(45))));
        // An unknown observation time is not fresh: freshness must be evidenced, not assumed.
        assertFalse(service.isSourceFresh(null));
    }

    // ------------------------------------------------------------ monotonic ordering

    @Test
    void anOlderSignalDoesNotRegressACase() {
        DisruptionCaseEntity existing = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        existing.setSignalVersion(5);
        lenient().when(caseRepository.findById("case-1")).thenReturn(Optional.of(existing));

        boolean applied = service.updateCase("case-1", 2, DisruptionStatus.MONITORING,
                Severity.STANDARD, 5, "older signal");

        assertFalse(applied, "a late-arriving older signal must not regress the case");
        assertEquals(DisruptionStatus.OPEN, existing.getStatus());
        assertEquals(45, existing.getDelayMinutes());
    }

    @Test
    void aNewerSignalAdvancesACase() {
        DisruptionCaseEntity existing = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        existing.setSignalVersion(1);
        lenient().when(caseRepository.findById("case-1")).thenReturn(Optional.of(existing));

        boolean applied = service.updateCase("case-1", 3, DisruptionStatus.RESOLVED,
                Severity.LOW_URGENCY, 0, "resolved");

        assertTrue(applied);
        assertEquals(DisruptionStatus.RESOLVED, existing.getStatus());
        assertEquals(3, existing.getSignalVersion());
    }

    // ------------------------------------------------------------ segment-scoped matching

    @Test
    void aBookingOnADifferentDateIsNotImpacted() {
        // The core fix: a delay today must not notify a passenger travelling next week.
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var otherDay = booking("j-1", "12951", "2026-12-25", "NDLS", "MMCT");

        assertEquals(ImpactLevel.NOT_IMPACTED, calculator.classify(c, otherDay));
    }

    @Test
    void aBookingOnADifferentTrainIsNotImpacted() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var otherTrain = booking("j-2", "12002", TODAY.toString(), "NDLS", "MMCT");

        assertEquals(ImpactLevel.NOT_IMPACTED, calculator.classify(c, otherTrain));
    }

    @Test
    void aBookingOnTheSameTrainAndDateIsImpacted() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var matching = booking("j-3", "12951", TODAY.toString(), "NDLS", "MMCT");

        assertEquals(ImpactLevel.IMPACTED, calculator.classify(c, matching));
    }

    @Test
    void aBookingOutsideTheAffectedSegmentIsNotImpacted() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, "NDLS", "MMCT", NOW);
        // Same train and date, but a different stretch of the route entirely.
        var elsewhere = booking("j-4", "12951", TODAY.toString(), "SBC", "MAS");

        assertEquals(ImpactLevel.NOT_IMPACTED, calculator.classify(c, elsewhere));
    }

    @Test
    void aBookingSharingASegmentEndpointIsImpacted() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, "NDLS", "MMCT", NOW);
        var sharesOrigin = booking("j-5", "12951", TODAY.toString(), "NDLS", "BRC");

        assertEquals(ImpactLevel.IMPACTED, calculator.classify(c, sharesOrigin));
    }

    @Test
    void anUndeterminableDateYieldsUnknownNotUnaffected() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var noDate = booking("j-6", "12951", null, "NDLS", "MMCT");

        // "We could not tell" must never be reported as "you are fine".
        assertEquals(ImpactLevel.UNKNOWN, calculator.classify(c, noDate));
    }

    @Test
    void aCaseWithNoServiceDateYieldsUnknownRatherThanMatchingEveryone() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        c.setJourneyDate(null);
        var anyBooking = booking("j-7", "12951", TODAY.toString(), "NDLS", "MMCT");

        assertEquals(ImpactLevel.UNKNOWN, calculator.classify(c, anyBooking),
                "without a date the match is unassessable, not a universal match");
    }

    // ------------------------------------------------------------ assessment persistence

    @Test
    void assessmentsRecordTheRuleVersionAndEvidence() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var matching = booking("j-8", "12951", TODAY.toString(), "NDLS", "MMCT");

        var assessments = calculator.assess(c, List.of(matching), "user-1");

        assertEquals(1, assessments.size());
        ImpactAssessmentEntity a = assessments.get(0);
        assertEquals(ImpactLevel.IMPACTED, a.getImpact());
        assertEquals(DisruptionCaseService.RULE_VERSION, a.getRuleVersion());
        assertEquals("user-1", a.getUserId());
        assertTrue(a.getEvidenceRefs().contains("case-1"),
                "the evidence must reference the case so a decision is explainable later");
    }

    @Test
    void anAssessmentFromAStaleSourceIsLabelledStale() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null,
                NOW.minus(Duration.ofHours(2)));
        var matching = booking("j-9", "12951", TODAY.toString(), "NDLS", "MMCT");

        var assessments = calculator.assess(c, List.of(matching), "user-1");

        // A downstream consumer can then choose not to act, without re-deriving freshness itself.
        assertEquals("STALE", assessments.get(0).getSourceFreshness());
    }

    @Test
    void aFreshSourceIsLabelledFresh() {
        DisruptionCaseEntity c = aCase(DisruptionCaseType.DELAY, 45, null, null, NOW);
        var matching = booking("j-10", "12951", TODAY.toString(), "NDLS", "MMCT");

        assertEquals("FRESH", calculator.assess(c, List.of(matching), "user-1")
                .get(0).getSourceFreshness());
    }
}
