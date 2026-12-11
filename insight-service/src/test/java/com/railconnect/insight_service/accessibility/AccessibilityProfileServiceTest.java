package com.railconnect.insight_service.accessibility;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies accessibility profile handling.
 * <p>
 * Two properties: needs are only ever applied with the passenger's consent, and deleting a profile
 * really deletes it. An accessibility profile is a record of a disability, so an unconsented profile
 * must not influence a journey and a withdrawn one must not linger.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Accessibility profile")
class AccessibilityProfileServiceTest {

    @Mock
    private AccessibilityProfileRepository repository;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String USER = "user-1";

    private AccessibilityProfileService service;

    @BeforeEach
    void setUp() {
        service = new AccessibilityProfileService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private AccessibilityProfileEntity profile(boolean consent, Boolean stepFree) {
        AccessibilityProfileEntity e = new AccessibilityProfileEntity();
        e.setUserId(USER);
        e.setConsentGranted(consent);
        e.setStepFreeRequired(stepFree);
        return e;
    }

    // ------------------------------------------------------------ consent gating

    @Test
    @DisplayName("needs are applied only with consent")
    void needsRequireConsent() {
        AccessibilityProfileEntity entity = profile(true, true);

        assertEquals(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), entity.statedNeeds());
    }

    @Test
    @DisplayName("an unconsented profile applies no needs")
    void unconsentedProfileAppliesNothing() {
        // An accessibility profile is sensitive personal data; using it without consent would be a
        // privacy violation regardless of how helpful the result is.
        AccessibilityProfileEntity entity = profile(false, true);

        assertTrue(entity.statedNeeds().isEmpty());
    }

    @Test
    @DisplayName("needsFor returns nothing when no profile exists")
    void noProfileYieldsNoNeeds() {
        when(repository.findById(USER)).thenReturn(Optional.empty());

        assertTrue(service.needsFor(USER).isEmpty());
    }

    @Test
    @DisplayName("needsFor returns nothing for an unconsented profile")
    void needsForRespectsConsent() {
        when(repository.findById(USER)).thenReturn(Optional.of(profile(false, true)));

        assertTrue(service.needsFor(USER).isEmpty());
    }

    // ------------------------------------------------------------ unstated is not false

    @Test
    @DisplayName("an unstated need is not treated as 'does not need it'")
    void unstatedIsNotFalse() {
        AccessibilityProfileEntity entity = new AccessibilityProfileEntity();
        entity.setUserId(USER);
        entity.setConsentGranted(true);
        // Every field left null: the passenger has stated nothing.
        entity.setStepFreeRequired(null);

        // Treating an unstated need as false would silently omit assistance the passenger requires.
        assertTrue(entity.statedNeeds().isEmpty());
        assertNull(entity.getStepFreeRequired());
    }

    @Test
    @DisplayName("an explicit false is also not a stated need")
    void explicitFalseIsNotANeed() {
        AccessibilityProfileEntity entity = profile(true, false);

        assertTrue(entity.statedNeeds().isEmpty());
    }

    @Test
    @DisplayName("all five needs are collected when stated")
    void allNeedsAreCollected() {
        AccessibilityProfileEntity entity = new AccessibilityProfileEntity();
        entity.setUserId(USER);
        entity.setConsentGranted(true);
        entity.setStepFreeRequired(true);
        entity.setWheelchairSpaceRequired(true);
        entity.setAssistanceRequired(true);
        entity.setLowVisionSupport(true);
        entity.setHearingSupport(true);

        assertEquals(5, entity.statedNeeds().size());
    }

    // ------------------------------------------------------------ save

    @Test
    @DisplayName("saving stamps the consent version")
    void savingStampsConsentVersion() {
        var saved = service.save(USER, new AccessibilityProfileService.ProfileUpdate(
                true, null, null, null, null, "needs a ramp", true));

        assertEquals(AccessibilityProfileService.ConsentVersion.CURRENT, saved.getConsentVersion());
        assertTrue(saved.isConsentGranted());
    }

    @Test
    @DisplayName("saving without consent clears the consent version")
    void savingWithoutConsentClearsVersion() {
        var saved = service.save(USER, new AccessibilityProfileService.ProfileUpdate(
                true, null, null, null, null, null, false));

        // No consent means no recorded agreement to a consent text.
        assertNull(saved.getConsentVersion());
        assertTrue(saved.statedNeeds().isEmpty());
    }

    @Test
    @DisplayName("saving replaces an existing profile rather than duplicating it")
    void savingReplacesExisting() {
        when(repository.findById(USER)).thenReturn(Optional.of(profile(true, true)));

        var saved = service.save(USER, new AccessibilityProfileService.ProfileUpdate(
                false, true, null, null, null, null, true));

        assertEquals(Boolean.FALSE, saved.getStepFreeRequired());
        assertEquals(Boolean.TRUE, saved.getWheelchairSpaceRequired());
    }

    // ------------------------------------------------------------ deletion

    @Test
    @DisplayName("deleting removes the profile")
    void deletingRemovesProfile() {
        when(repository.existsById(USER)).thenReturn(true);

        assertTrue(service.delete(USER));

        // A real delete, not a soft flag: a passenger who withdraws their accessibility data is
        // entitled to have it gone, and a retained row is a retained record of a disability.
        verify(repository).deleteById(USER);
    }

    @Test
    @DisplayName("deleting a non-existent profile reports failure")
    void deletingMissingProfileReportsFailure() {
        when(repository.existsById(USER)).thenReturn(false);

        assertFalse(service.delete(USER));
    }

    @Test
    @DisplayName("after deletion no needs are applied")
    void afterDeletionNoNeedsApply() {
        when(repository.findById(USER)).thenReturn(Optional.empty());

        assertTrue(service.needsFor(USER).isEmpty());
    }
}
