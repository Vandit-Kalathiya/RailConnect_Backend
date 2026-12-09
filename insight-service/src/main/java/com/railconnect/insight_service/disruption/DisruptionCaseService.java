package com.railconnect.insight_service.disruption;

import com.railconnect.insight_service.engagement.trigger.Severity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Turns operational signals into versioned disruption cases (T17 / Notion Feature 02).
 * <p>
 * Three properties govern this class:
 * <ol>
 *   <li><b>Deduplication.</b> The same observation delivered twice must not raise two cases, and a
 *       genuinely new observation of the same train later must. The key is
 *       {@code (sourceEventId, payloadHash, observedAt)}.</li>
 *   <li><b>Monotonic ordering.</b> A late-arriving older signal must not regress a case's status or
 *       severity.</li>
 *   <li><b>Quarantine, not discard.</b> An uninterpretable signal is recorded so a malformed
 *       producer is discoverable, rather than silently reducing disruption coverage.</li>
 * </ol>
 */
@Service
public class DisruptionCaseService {

    private static final Logger log = LoggerFactory.getLogger(DisruptionCaseService.class);

    /** Rule version, so an assessment can be re-evaluated when the rules change. */
    static final String RULE_VERSION = "impact-rules@1.0.0";

    /** How old a source observation may be before it stops being treated as current. */
    private static final Duration SOURCE_FRESHNESS = Duration.ofMinutes(30);

    /** Delay at or above which a case is opened rather than merely monitored. */
    static final int OPEN_DELAY_THRESHOLD_MINUTES = 20;

    private final DisruptionCaseRepository caseRepository;
    private final QuarantinedSignalRepository quarantineRepository;
    private final Clock clock;

    public DisruptionCaseService(DisruptionCaseRepository caseRepository,
                                 QuarantinedSignalRepository quarantineRepository,
                                 Clock clock) {
        this.caseRepository = caseRepository;
        this.quarantineRepository = quarantineRepository;
        this.clock = clock;
    }

    /**
     * Records a signal as a case.
     *
     * @return the case, or empty when the signal was a duplicate
     */
    @Transactional
    public Optional<DisruptionCaseEntity> recordSignal(OperationalSignal signal) {
        if (signal == null) {
            return Optional.empty();
        }

        String problem = validate(signal);
        if (problem != null) {
            quarantine("disruption", problem, describe(signal));
            return Optional.empty();
        }

        Instant now = clock.instant();
        String hash = signal.payloadHash();

        // Exact redelivery of the same observation: already recorded, so nothing to do.
        Optional<DisruptionCaseEntity> existing = caseRepository
                .findBySourceEventIdAndPayloadHashAndObservedAt(
                        signal.sourceEventId(), hash, signal.observedAt());
        if (existing.isPresent()) {
            log.debug("Ignoring duplicate disruption signal '{}' for train {}",
                    signal.sourceEventId(), signal.trainNumber());
            return Optional.empty();
        }

        DisruptionStatus status = statusFor(signal, now);
        Severity severity = severityFor(signal);

        DisruptionCaseEntity entity = new DisruptionCaseEntity();
        entity.setSourceEventId(signal.sourceEventId());
        entity.setPayloadHash(hash);
        entity.setObservedAt(signal.observedAt());
        entity.setTrainNumber(signal.trainNumber());
        entity.setJourneyDate(signal.journeyDate());
        entity.setCaseType(signal.type());
        entity.setSeverity(severity);
        entity.setStatus(status);
        entity.setDelayMinutes(signal.delayMinutes());
        entity.setAffectedFrom(signal.affectedFrom());
        entity.setAffectedTo(signal.affectedTo());
        entity.setDescription(describe(signal));
        entity.setSource(signal.source());
        entity.setSourceAsOf(signal.observedAt());
        entity.setSignalVersion(signal.signalVersion());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);

        DisruptionCaseEntity saved = caseRepository.save(entity);
        log.info("Recorded disruption case {} ({} {} on train {}, status {})",
                saved.getId(), signal.type(), signal.delayMinutes() != null ? signal.delayMinutes() + "m" : "n/a",
                signal.trainNumber(), status);
        return Optional.of(saved);
    }

    /**
     * Applies a newer signal to an existing case.
     *
     * @return true when applied; false when the signal was older than what is recorded
     */
    @Transactional
    public boolean updateCase(String caseId, long signalVersion, DisruptionStatus status,
                              Severity severity, Integer delayMinutes, String description) {
        Instant now = clock.instant();
        return caseRepository.findById(caseId)
                .map(entity -> {
                    boolean applied = entity.applyIfNewer(signalVersion, status, severity,
                            delayMinutes, description, now, now);
                    if (applied) {
                        caseRepository.save(entity);
                    } else {
                        log.debug("Ignoring out-of-order signal version {} for case {} (recorded {})",
                                signalVersion, caseId, entity.getSignalVersion());
                    }
                    return applied;
                })
                .orElse(false);
    }

    /**
     * Whether a source observation is still current.
     * <p>
     * A stale observation is not treated as live: the blueprint's rule is that a stale reading
     * presented as current is worse than no reading, because it invites action on something that may
     * already have changed.
     */
    public boolean isSourceFresh(Instant observedAt) {
        if (observedAt == null) {
            return false;
        }
        Instant now = clock.instant();
        Duration age = Duration.between(observedAt, now);
        return !age.isNegative() && age.compareTo(SOURCE_FRESHNESS) <= 0;
    }

    /** Records an uninterpretable signal so a malformed producer is discoverable. */
    @Transactional
    public void quarantine(String topic, String reason, String rawPayload) {
        quarantineRepository.save(new QuarantinedSignalEntity(topic, reason, rawPayload, null, null));
        log.warn("Quarantined disruption signal from '{}': {}", topic, reason);
    }

    /**
     * @return a description of the problem, or null when the signal is usable.
     *         A signal missing its train number cannot be matched to any booking, and one missing a
     *         type cannot be interpreted, so both are unassessable rather than "unknown".
     */
    private String validate(OperationalSignal signal) {
        if (signal.trainNumber() == null || signal.trainNumber().isBlank()) {
            return "signal has no train number";
        }
        if (signal.type() == null) {
            return "signal has no disruption type";
        }
        if (signal.observedAt() == null) {
            return "signal has no observation time";
        }
        if (signal.type() == DisruptionCaseType.DELAY
                && (signal.delayMinutes() == null || signal.delayMinutes() < 0)) {
            return "delay signal has no usable delay duration";
        }
        return null;
    }

    /**
     * Derives the case status.
     * <p>
     * A delay below the open threshold is monitored rather than opened, so passengers are not alerted
     * for a minor delay that may resolve itself. A stale observation becomes {@code UNKNOWN}: the
     * signal was received but cannot be treated as describing the present.
     */
    private DisruptionStatus statusFor(OperationalSignal signal, Instant now) {
        if (!isSourceFreshAt(signal.observedAt(), now)) {
            return DisruptionStatus.UNKNOWN;
        }
        return switch (signal.type()) {
            case CANCELLATION -> DisruptionStatus.OPEN;
            case DELAY -> signal.delayMinutes() != null
                    && signal.delayMinutes() >= OPEN_DELAY_THRESHOLD_MINUTES
                    ? DisruptionStatus.OPEN
                    : DisruptionStatus.MONITORING;
            case DIVERSION, PLATFORM_CHANGE -> DisruptionStatus.OPEN;
        };
    }

    private boolean isSourceFreshAt(Instant observedAt, Instant now) {
        Duration age = Duration.between(observedAt, now);
        return !age.isNegative() && age.compareTo(SOURCE_FRESHNESS) <= 0;
    }

    /** Cancellations are always time-sensitive; a long delay is too. */
    private Severity severityFor(OperationalSignal signal) {
        if (signal.type() == DisruptionCaseType.CANCELLATION) {
            return Severity.TIME_SENSITIVE;
        }
        if (signal.type() == DisruptionCaseType.DELAY && signal.delayMinutes() != null
                && signal.delayMinutes() >= 60) {
            return Severity.TIME_SENSITIVE;
        }
        if (signal.type() == DisruptionCaseType.DIVERSION) {
            return Severity.TIME_SENSITIVE;
        }
        return Severity.STANDARD;
    }

    private static String describe(OperationalSignal signal) {
        return "%s train %s%s".formatted(
                signal.type() != null ? signal.type() : "UNKNOWN",
                signal.trainNumber() != null ? signal.trainNumber() : "?",
                signal.delayMinutes() != null ? " (" + signal.delayMinutes() + " min)" : "");
    }
}
