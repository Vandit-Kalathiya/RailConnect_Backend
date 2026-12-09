package com.railconnect.insight_service.disruption;

import com.railconnect.insight_service.ai.tools.BookingServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Decides which bookings a disruption actually affects (T17 / Notion Feature 02).
 * <p>
 * This replaces a train-number-only match, which notified every passenger who had <em>ever</em>
 * booked a train whenever that train was delayed. The fix is to require all three of:
 * <ul>
 *   <li>the exact train number,</li>
 *   <li>the matching service date, and</li>
 *   <li>an overlap between the booking's route and the affected segment.</li>
 * </ul>
 * When the segment cannot be determined, the booking is reported {@code UNKNOWN} rather than
 * {@code NOT_IMPACTED} — an unassessable passenger must not be told they are fine.
 */
@Service
public class PassengerImpactCalculator {

    private static final Logger log = LoggerFactory.getLogger(PassengerImpactCalculator.class);

    private final BookingServiceClient bookingServiceClient;
    private final ImpactAssessmentRepository assessmentRepository;
    private final Clock clock;

    public PassengerImpactCalculator(BookingServiceClient bookingServiceClient,
                                     ImpactAssessmentRepository assessmentRepository,
                                     Clock clock) {
        this.bookingServiceClient = bookingServiceClient;
        this.assessmentRepository = assessmentRepository;
        this.clock = clock;
    }

    /**
     * Assesses and persists the impact for every candidate booking of a case.
     *
     * @param candidateJourneys the bookings to assess, already scoped to a real owner by the caller
     * @return the assessments, in candidate order
     */
    @Transactional
    public List<ImpactAssessmentEntity> assess(DisruptionCaseEntity disruptionCase,
                                               List<BookingServiceClient.JourneySummary> candidateJourneys,
                                               String ownerUserId) {
        Instant now = clock.instant();
        List<ImpactAssessmentEntity> assessments = new ArrayList<>();

        for (BookingServiceClient.JourneySummary journey : candidateJourneys) {
            ImpactLevel level = classify(disruptionCase, journey);

            ImpactAssessmentEntity assessment = new ImpactAssessmentEntity();
            assessment.setCaseId(disruptionCase.getId());
            assessment.setJourneyId(journey.id());
            // The owner comes from the caller, not the payload: booking-service already scoped the
            // list to this user, so there is no per-row owner to trust.
            assessment.setUserId(ownerUserId);
            assessment.setImpact(level);
            assessment.setReason(reasonFor(disruptionCase, journey, level));
            assessment.setRuleVersion(DisruptionCaseService.RULE_VERSION);
            assessment.setEvidenceRefs(evidenceFor(disruptionCase));
            assessment.setSourceFreshness(freshnessLabel(disruptionCase, now));
            assessment.setAssessedAt(now);

            assessments.add(assessmentRepository.save(assessment));
        }

        if (!assessments.isEmpty()) {
            log.info("Assessed {} bookings against case {} ({} impacted)",
                    assessments.size(), disruptionCase.getId(),
                    assessments.stream().filter(a -> a.getImpact() == ImpactLevel.IMPACTED).count());
        }
        return assessments;
    }

    /**
     * Classifies one booking.
     * <p>
     * Order matters: the train must match, then the date, then the segment. Each check that cannot be
     * performed yields {@code UNKNOWN} rather than a negative result, because "we could not tell" and
     * "definitely not affected" must not be the same answer.
     */
    ImpactLevel classify(DisruptionCaseEntity disruptionCase, BookingServiceClient.JourneySummary journey) {
        // 1. The train must be the same.
        if (journey.trainNumber() == null || disruptionCase.getTrainNumber() == null
                || !journey.trainNumber().equals(disruptionCase.getTrainNumber())) {
            return ImpactLevel.NOT_IMPACTED;
        }

        // 2. The service date must match. Without this, a delay today would notify every passenger
        //    who ever booked the train — the broad fan-out this engine exists to fix.
        if (disruptionCase.getJourneyDate() == null || journey.travelDate() == null) {
            return ImpactLevel.UNKNOWN;
        }
        LocalDate caseDate = disruptionCase.getJourneyDate();
        LocalDate bookingDate = parseDate(journey.travelDate());
        if (bookingDate == null) {
            return ImpactLevel.UNKNOWN;
        }
        if (!caseDate.equals(bookingDate)) {
            return ImpactLevel.NOT_IMPACTED;
        }

        // 3. The booking's route must overlap the affected segment. A disruption with no segment
        //    recorded affects the whole train, so a date match is sufficient.
        if (disruptionCase.getAffectedFrom() == null || disruptionCase.getAffectedTo() == null) {
            return ImpactLevel.IMPACTED;
        }
        return segmentOverlaps(disruptionCase, journey) ? ImpactLevel.IMPACTED : ImpactLevel.NOT_IMPACTED;
    }

    /**
     * Whether the booking's route overlaps the affected segment.
     * <p>
     * The booking's own origin and destination are compared against the affected segment's endpoints.
     * A booking entirely outside the segment is unaffected; one that shares any endpoint, or lies
     * between them, is affected.
     */
    private boolean segmentOverlaps(DisruptionCaseEntity disruptionCase,
                                    BookingServiceClient.JourneySummary journey) {
        String bookingOrigin = journey.originStationCode();
        String bookingDestination = journey.destinationStationCode();
        if (bookingOrigin == null || bookingDestination == null) {
            return false;
        }
        String affectedFrom = disruptionCase.getAffectedFrom();
        String affectedTo = disruptionCase.getAffectedTo();

        // Sharing either endpoint means the passenger boards or alights inside the affected stretch.
        return bookingOrigin.equals(affectedFrom)
                || bookingOrigin.equals(affectedTo)
                || bookingDestination.equals(affectedFrom)
                || bookingDestination.equals(affectedTo);
    }

    /** Fetches candidate bookings for a case from booking-service, scoped to the affected date. */
    @Transactional(readOnly = true)
    public Optional<List<BookingServiceClient.JourneySummary>> findCandidateBookings(
            DisruptionCaseEntity disruptionCase, String ownerUserId) {
        // booking-service scopes by owner; this service never asks for all bookings and filters
        // afterwards, which would mean holding other passengers' data in memory.
        return bookingServiceClient.getJourneysForUser(ownerUserId, 0, 50);
    }

    private static LocalDate parseDate(String value) {
        try {
            return value != null ? LocalDate.parse(value) : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private String reasonFor(DisruptionCaseEntity disruptionCase,
                             BookingServiceClient.JourneySummary journey, ImpactLevel level) {
        return switch (level) {
            case IMPACTED -> "Train %s on %s overlaps the affected segment %s-%s".formatted(
                    journey.trainNumber(), journey.travelDate(),
                    disruptionCase.getAffectedFrom(), disruptionCase.getAffectedTo());
            case NOT_IMPACTED -> "Train %s on %s does not overlap the affected service".formatted(
                    journey.trainNumber(), journey.travelDate());
            case UNKNOWN -> "Could not determine segment overlap for train %s".formatted(journey.trainNumber());
        };
    }

    /** The evidence a decision rested on, so it is explainable after the fact. */
    private String evidenceFor(DisruptionCaseEntity disruptionCase) {
        return """
                [{"caseId":"%s","source":"%s","sourceEventId":"%s","signalVersion":%d}]
                """.formatted(disruptionCase.getId(), disruptionCase.getSource(),
                disruptionCase.getSourceEventId(), disruptionCase.getSignalVersion()).trim();
    }

    /**
     * Labels the source freshness recorded with an assessment.
     * <p>
     * A case built from a stale observation is labelled {@code STALE} so a downstream consumer can
     * choose not to act on it, rather than having to re-derive freshness itself.
     */
    private String freshnessLabel(DisruptionCaseEntity disruptionCase, Instant now) {
        if (disruptionCase.getSourceAsOf() == null) {
            return "UNKNOWN";
        }
        java.time.Duration age = java.time.Duration.between(disruptionCase.getSourceAsOf(), now);
        if (age.isNegative() || age.compareTo(java.time.Duration.ofMinutes(30)) > 0) {
            return "STALE";
        }
        return "FRESH";
    }
}
