package com.railconnect.insight_service.accessibility;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/**
 * A passenger's stated accessibility needs (T24 / Notion Feature 14).
 * <p>
 * Every field is opt-in and explicitly set by the passenger. A {@code null} means "not stated", which
 * is deliberately different from {@code false}: treating an unstated need as "does not need it"
 * would silently omit assistance a passenger requires.
 * <p>
 * Needs are never inferred from behaviour, booking history, or anything else. A passenger states
 * them or the system does not know them.
 */
@Entity
@Table(name = "accessibility_profile")
@Getter
@Setter
@NoArgsConstructor
public class AccessibilityProfileEntity {

    @Id
    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "step_free_required")
    private Boolean stepFreeRequired;

    @Column(name = "wheelchair_space_required")
    private Boolean wheelchairSpaceRequired;

    @Column(name = "assistance_required")
    private Boolean assistanceRequired;

    @Column(name = "low_vision_support")
    private Boolean lowVisionSupport;

    @Column(name = "hearing_support")
    private Boolean hearingSupport;

    @Column(name = "notes", length = 500)
    private String notes;

    /** Consent to apply this profile. Absent consent means the needs are not used. */
    @Column(name = "consent_granted", nullable = false)
    private boolean consentGranted = false;

    @Column(name = "consent_version", length = 20)
    private String consentVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * The needs this passenger has stated.
     * <p>
     * Returns an empty set when consent has not been granted, so an unconsented profile cannot
     * influence a journey. A {@code null} field is not included: unstated is not the same as
     * "does not need".
     */
    public Set<AccessibilityNeed> statedNeeds() {
        if (!consentGranted) {
            return Set.of();
        }
        Set<AccessibilityNeed> needs = EnumSet.noneOf(AccessibilityNeed.class);
        if (Boolean.TRUE.equals(stepFreeRequired)) {
            needs.add(AccessibilityNeed.STEP_FREE_REQUIRED);
        }
        if (Boolean.TRUE.equals(wheelchairSpaceRequired)) {
            needs.add(AccessibilityNeed.WHEELCHAIR_SPACE_REQUIRED);
        }
        if (Boolean.TRUE.equals(assistanceRequired)) {
            needs.add(AccessibilityNeed.ASSISTANCE_REQUIRED);
        }
        if (Boolean.TRUE.equals(lowVisionSupport)) {
            needs.add(AccessibilityNeed.LOW_VISION_SUPPORT);
        }
        if (Boolean.TRUE.equals(hearingSupport)) {
            needs.add(AccessibilityNeed.HEARING_SUPPORT);
        }
        return needs;
    }
}
