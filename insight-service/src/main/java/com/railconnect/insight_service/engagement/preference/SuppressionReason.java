package com.railconnect.insight_service.engagement.preference;

/**
 * Why a notification was or was not delivered.
 * <p>
 * Persisted with every decision so "why did this user not receive this message?" is answerable after
 * the fact. Without it, a suppressed notification is indistinguishable from one that was never
 * generated, and the only way to investigate is to re-run and hope.
 */
public enum SuppressionReason {
    /** Inside the user's quiet hours. */
    QUIET_HOURS,
    /** The per-severity quota for this category is exhausted. */
    FREQUENCY_CAPPED,
    /** The same incident was already notified within the deduplication window. */
    DEDUPLICATED,
    /** The user opted out of this category. */
    OPTED_OUT,
    /** The master switch is off. */
    DISABLED,
    /** Preferences could not be resolved, so delivery failed closed. */
    NO_PREFERENCES,
    /** No channel the user permits is available. */
    NO_CHANNEL
}
