package com.railconnect.insight_service.accessibility;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;

/**
 * Manages a passenger's accessibility profile (T24 / Notion Feature 14).
 * <p>
 * The profile is opt-in, editable and deletable. Nothing is ever inferred: needs come from the
 * passenger or they do not exist. The user id is always supplied by the caller's authenticated
 * context, never by a request body, so one passenger cannot read or edit another's profile.
 */
@Service
public class AccessibilityProfileService {

    private final AccessibilityProfileRepository repository;
    private final Clock clock;

    public AccessibilityProfileService(AccessibilityProfileRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** The passenger's profile, if they have one. */
    @Transactional(readOnly = true)
    public Optional<AccessibilityProfileEntity> find(String userId) {
        return repository.findById(userId);
    }

    /**
     * The needs to apply for a passenger.
     * <p>
     * Returns an empty set when there is no profile or consent was not granted, so an unconsented or
     * absent profile cannot influence which journeys are offered.
     */
    @Transactional(readOnly = true)
    public Set<AccessibilityNeed> needsFor(String userId) {
        return repository.findById(userId)
                .map(AccessibilityProfileEntity::statedNeeds)
                .orElse(Set.of());
    }

    /** Creates or replaces the passenger's profile. */
    @Transactional
    public AccessibilityProfileEntity save(String userId, ProfileUpdate update) {
        AccessibilityProfileEntity entity = repository.findById(userId)
                .orElseGet(AccessibilityProfileEntity::new);

        boolean creating = entity.getUserId() == null;
        entity.setUserId(userId);
        entity.setStepFreeRequired(update.stepFreeRequired());
        entity.setWheelchairSpaceRequired(update.wheelchairSpaceRequired());
        entity.setAssistanceRequired(update.assistanceRequired());
        entity.setLowVisionSupport(update.lowVisionSupport());
        entity.setHearingSupport(update.hearingSupport());
        entity.setNotes(update.notes());
        entity.setConsentGranted(update.consentGranted());
        entity.setConsentVersion(update.consentGranted() ? ConsentVersion.CURRENT : null);
        entity.setUpdatedAt(clock.instant());
        if (creating) {
            entity.setCreatedAt(clock.instant());
        }
        return repository.save(entity);
    }

    /**
     * Deletes the passenger's profile.
     * <p>
     * A real delete rather than a soft flag: a passenger who withdraws their accessibility data is
     * entitled to have it gone, and a retained row is a retained record of a disability.
     *
     * @return true when a profile existed and was removed
     */
    @Transactional
    public boolean delete(String userId) {
        if (!repository.existsById(userId)) {
            return false;
        }
        repository.deleteById(userId);
        return true;
    }

    /** A validated profile update. The user id is never part of the body. */
    public record ProfileUpdate(Boolean stepFreeRequired, Boolean wheelchairSpaceRequired,
                                Boolean assistanceRequired, Boolean lowVisionSupport,
                                Boolean hearingSupport, String notes, boolean consentGranted) {
    }

    /** Version of the consent text. Bump when what consent covers changes materially. */
    public static final class ConsentVersion {
        public static final String CURRENT = "2026-01";

        private ConsentVersion() {
        }
    }
}
