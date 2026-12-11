package com.railconnect.insight_service.accessibility;

/**
 * An accessibility requirement a passenger may state.
 * <p>
 * Bounded vocabulary, so a requirement cannot be invented. Each maps to the station attribute that
 * must be verified present for a journey to be suitable.
 */
public enum AccessibilityNeed {
    /** The journey must be usable without stairs. */
    STEP_FREE_REQUIRED,
    /** A wheelchair space must be available on the train. */
    WHEELCHAIR_SPACE_REQUIRED,
    /** Staff assistance must be requestable at the stations involved. */
    ASSISTANCE_REQUIRED,
    /** Low-vision support (tactile paving, audio announcements) must be present. */
    LOW_VISION_SUPPORT,
    /** Hearing support (visual displays, staff signing) must be present. */
    HEARING_SUPPORT
}
