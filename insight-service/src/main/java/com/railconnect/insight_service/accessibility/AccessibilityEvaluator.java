package com.railconnect.insight_service.accessibility;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministically evaluates whether a journey suits a passenger's stated needs
 * (T24 / Notion Feature 14).
 * <p>
 * The rule that governs everything here: <b>missing data is {@code UNKNOWN}, never {@code PASS}</b>.
 * A passenger who needs step-free access must not be told a route is suitable because nobody
 * recorded whether the station has a lift. The absence of a finding is not a finding, so
 * {@code UNKNOWN} is treated as a failure by the filter and the route is withheld.
 * <p>
 * The evaluation is deterministic and lives in Java. Which journeys are suitable for a passenger
 * with accessibility needs is not a judgement to delegate to a model.
 */
@Service
public class AccessibilityEvaluator {

    private static final Logger log = LoggerFactory.getLogger(AccessibilityEvaluator.class);

    /**
     * Which station attributes satisfy each need.
     * <p>
     * A need may be satisfied by more than one provision; any of them is sufficient. Mapping the
     * relationship explicitly keeps the rule reviewable, rather than embedding it in a chain of
     * conditionals.
     */
    private static final Map<AccessibilityNeed, Set<StationAccessibilityAttribute>> SATISFIED_BY =
            new EnumMap<>(AccessibilityNeed.class);

    static {
        SATISFIED_BY.put(AccessibilityNeed.STEP_FREE_REQUIRED,
                Set.of(StationAccessibilityAttribute.STEP_FREE_ACCESS));
        SATISFIED_BY.put(AccessibilityNeed.WHEELCHAIR_SPACE_REQUIRED,
                Set.of(StationAccessibilityAttribute.WHEELCHAIR_SPACE));
        SATISFIED_BY.put(AccessibilityNeed.ASSISTANCE_REQUIRED,
                Set.of(StationAccessibilityAttribute.ASSISTANCE_DESK));
        // Low-vision support is satisfied by any of several provisions.
        SATISFIED_BY.put(AccessibilityNeed.LOW_VISION_SUPPORT,
                Set.of(StationAccessibilityAttribute.TACTILE_PAVING,
                        StationAccessibilityAttribute.BRAILLE_SIGNAGE,
                        StationAccessibilityAttribute.AUDIO_ANNOUNCEMENT));
        SATISFIED_BY.put(AccessibilityNeed.HEARING_SUPPORT,
                Set.of(StationAccessibilityAttribute.VISUAL_DISPLAY));
    }

    private final StationAccessibilityAttributeRepository attributeRepository;
    private final Clock clock;

    public AccessibilityEvaluator(StationAccessibilityAttributeRepository attributeRepository,
                                  Clock clock) {
        this.attributeRepository = attributeRepository;
        this.clock = clock;
    }

    /**
     * Evaluates one need against one station.
     *
     * @return {@code PASS} when a verified current attribute satisfies the need, {@code FAIL} when a
     *         verified current record says the provision is absent, otherwise {@code UNKNOWN}
     */
    public AccessibilityOutcome evaluate(AccessibilityNeed need, String stationCode) {
        if (need == null || stationCode == null || stationCode.isBlank()) {
            return AccessibilityOutcome.UNKNOWN;
        }
        Instant now = clock.instant();
        Set<StationAccessibilityAttribute> satisfying = SATISFIED_BY.getOrDefault(need, Set.of());

        List<StationAccessibilityAttributeEntity> attributes =
                attributeRepository.findByStationCode(stationCode);

        boolean sawAbsentRecord = false;
        for (StationAccessibilityAttributeEntity attribute : attributes) {
            if (!satisfying.contains(attribute.getAttribute())) {
                continue;
            }
            // An expired or future-dated record is not evidence of anything.
            if (!attribute.isCurrentAt(now)) {
                continue;
            }
            if (attribute.isPresent()) {
                return AccessibilityOutcome.PASS;
            }
            sawAbsentRecord = true;
        }

        // A verified "absent" is a real finding and yields FAIL. Anything else - no record, or only
        // expired records - yields UNKNOWN, which the filter treats as a failure.
        return sawAbsentRecord ? AccessibilityOutcome.FAIL : AccessibilityOutcome.UNKNOWN;
    }

    /**
     * Evaluates every stated need across a journey's stations.
     * <p>
     * The overall result is the worst outcome across all needs and stations. {@code UNKNOWN} is
     * ranked with {@code FAIL} rather than ignored, because an unverified requirement is not a
     * satisfied one.
     */
    public Assessment assess(Set<AccessibilityNeed> needs, List<String> stationCodes) {
        if (needs == null || needs.isEmpty()) {
            return new Assessment(true, AccessibilityOutcome.PASS, List.of(),
                    "No accessibility needs are stated.");
        }
        if (stationCodes == null || stationCodes.isEmpty()) {
            // With no stations to check, nothing can be verified.
            return new Assessment(false, AccessibilityOutcome.UNKNOWN, List.of(),
                    "The journey's stations could not be determined.");
        }

        List<NeedResult> results = new ArrayList<>();
        AccessibilityOutcome overall = AccessibilityOutcome.PASS;

        for (AccessibilityNeed need : needs) {
            for (String station : stationCodes) {
                AccessibilityOutcome outcome = evaluate(need, station);
                results.add(new NeedResult(need, station, outcome));

                if (outcome != AccessibilityOutcome.PASS) {
                    overall = worst(overall, outcome);
                }
            }
        }

        boolean suitable = overall == AccessibilityOutcome.PASS;
        if (!suitable) {
            log.debug("Accessibility assessment failed with {}: {}", overall, results.stream()
                    .filter(r -> r.outcome() != AccessibilityOutcome.PASS)
                    .map(r -> r.need() + "@" + r.station() + "=" + r.outcome())
                    .toList());
        }
        return new Assessment(suitable, overall, results, describe(overall));
    }

    /** Whether a journey may be offered to this passenger. */
    public boolean isSuitable(Set<AccessibilityNeed> needs, List<String> stationCodes) {
        return assess(needs, stationCodes).suitable();
    }

    /**
     * Ranks two non-passing outcomes.
     * <p>
     * {@code FAIL} is reported over {@code UNKNOWN} when both occur, because a verified absence is a
     * more definite reason than an absence of data — and a passenger is better served by the
     * concrete reason.
     */
    private static AccessibilityOutcome worst(AccessibilityOutcome a, AccessibilityOutcome b) {
        if (a == AccessibilityOutcome.FAIL || b == AccessibilityOutcome.FAIL) {
            return AccessibilityOutcome.FAIL;
        }
        return AccessibilityOutcome.UNKNOWN;
    }

    private static String describe(AccessibilityOutcome overall) {
        return switch (overall) {
            case PASS -> "This journey meets your stated accessibility needs.";
            case FAIL -> "This journey does not meet your stated accessibility needs.";
            case UNKNOWN -> "We could not confirm that this journey meets your stated accessibility "
                    + "needs, so we are not recommending it.";
        };
    }

    /** One need evaluated at one station. */
    public record NeedResult(AccessibilityNeed need, String station, AccessibilityOutcome outcome) {
    }

    /**
     * The overall assessment.
     *
     * @param suitable whether the journey may be offered
     * @param overall  the worst outcome across all needs and stations
     * @param results  each need/station evaluation, so a refusal is explainable
     * @param message  a passenger-facing explanation
     */
    public record Assessment(boolean suitable, AccessibilityOutcome overall,
                             List<NeedResult> results, String message) {
    }
}
