package com.railconnect.insight_service.accessibility;

/**
 * A verified station accessibility attribute.
 * <p>
 * Bounded vocabulary. Each value names a physical provision that must be present for the
 * corresponding need to be satisfiable.
 */
public enum StationAccessibilityAttribute {
    STEP_FREE_ACCESS,
    WHEELCHAIR_SPACE,
    TACTILE_PAVING,
    BRAILLE_SIGNAGE,
    AUDIO_ANNOUNCEMENT,
    VISUAL_DISPLAY,
    ASSISTANCE_DESK,
    ACCESSIBLE_RESTROOM,
    LOW_PLATFORM_VEHICLE
}
