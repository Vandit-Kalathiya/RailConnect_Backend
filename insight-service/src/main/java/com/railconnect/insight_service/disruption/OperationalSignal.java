package com.railconnect.insight_service.disruption;

/**
 * An operational signal observed from an authoritative source, before it becomes a case.
 * <p>
 * Deliberately a separate type from the case: normalisation and validation happen here, so an
 * uninterpretable signal can be quarantined without ever creating a case row.
 *
 * @param sourceEventId the producer's event id, for deduplication
 * @param trainNumber   the train the signal concerns
 * @param journeyDate   the service date, when the producer reports it; null otherwise
 * @param type          the disruption kind
 * @param delayMinutes  delay in minutes, for DELAY signals
 * @param affectedFrom  station code the disruption starts from, when known
 * @param affectedTo    station code it extends to, when known
 * @param observedAt    when the source observed the condition
 * @param source        the authoritative system
 * @param signalVersion monotonic ordering key for this train's signals
 */
public record OperationalSignal(
        String sourceEventId,
        String trainNumber,
        java.time.LocalDate journeyDate,
        DisruptionCaseType type,
        Integer delayMinutes,
        String affectedFrom,
        String affectedTo,
        java.time.Instant observedAt,
        String source,
        long signalVersion) {

    /**
     * A stable hash of the semantically meaningful fields.
     * <p>
     * Used with the source event id and observation time to deduplicate: the same underlying event
     * redelivered produces the same hash and is recognised, while a genuinely new observation of the
     * same train at a later time produces a different one and is not.
     */
    public String payloadHash() {
        String canonical = String.join("|",
                nullSafe(trainNumber),
                journeyDate != null ? journeyDate.toString() : "",
                type != null ? type.name() : "",
                delayMinutes != null ? delayMinutes.toString() : "",
                nullSafe(affectedFrom),
                nullSafe(affectedTo));
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            // SHA-256 is required by the platform; if it is missing something is fundamentally wrong.
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static String nullSafe(String value) {
        return value != null ? value : "";
    }
}
