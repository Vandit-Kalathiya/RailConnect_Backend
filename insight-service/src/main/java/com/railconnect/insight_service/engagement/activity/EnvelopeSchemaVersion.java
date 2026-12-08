package com.railconnect.insight_service.engagement.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Decides whether this consumer can interpret an event envelope's schema version.
 * <p>
 * Without this, a producer that starts emitting a newer envelope shape would have its events
 * processed as if they were the current format — fields would be silently missing or misread, and
 * the projections would be quietly wrong rather than visibly broken. Version negotiation turns that
 * into an explicit, observable decision.
 * <p>
 * The policy is:
 * <ul>
 *   <li>Exact known version → process.</li>
 *   <li>Absent version → process, because producers that predate versioning emitted the original
 *       format.</li>
 *   <li>Any other version → <b>refuse</b>, including a newer minor version. Matching is exact
 *       rather than "same major": an unverified minor bump might have changed a field's meaning,
 *       and the whole point of this class is that an explicitly refused event beats a confidently
 *       misread one. Add a version to {@link #SUPPORTED} once it has actually been reviewed.</li>
 * </ul>
 */
public final class EnvelopeSchemaVersion {

    private static final Logger log = LoggerFactory.getLogger(EnvelopeSchemaVersion.class);

    /** The version this consumer was written against. */
    public static final String CURRENT_VERSION = "1.0";

    /**
     * Versions this consumer can interpret. Add an entry only after reviewing the format change —
     * never widen this to a prefix match.
     */
    private static final Set<String> SUPPORTED = Set.of("1.0");

    private EnvelopeSchemaVersion() {
    }

    /**
     * @param version the envelope's declared version, possibly null (older producers omitted it)
     * @return true when the event may be processed.
     */
    public static boolean isSupported(String version) {
        if (version == null || version.isBlank()) {
            // Producers that predate versioning are treated as the original format.
            return true;
        }
        String normalized = version.trim();
        if (SUPPORTED.contains(normalized)) {
            return true;
        }

        if (isNewerThanCurrent(normalized)) {
            log.warn("Refusing event with unsupported envelope version '{}' (this consumer supports {}). "
                            + "The producer is ahead of this deployment; the event will not be projected "
                            + "rather than risk misreading it.",
                    normalized, SUPPORTED);
        } else {
            log.warn("Refusing event with unrecognised envelope version '{}' (supported: {}).",
                    normalized, SUPPORTED);
        }
        return false;
    }

    /**
     * Compares major versions only. A minor bump is assumed additive and is accepted by a reader of
     * the same major; a major bump may be breaking and is refused.
     */
    private static boolean isNewerThanCurrent(String version) {
        try {
            int major = parseMajor(version);
            return major > parseMajor(CURRENT_VERSION);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static int parseMajor(String version) {
        int dot = version.indexOf('.');
        String majorPart = dot >= 0 ? version.substring(0, dot) : version;
        return Integer.parseInt(majorPart.trim());
    }
}
