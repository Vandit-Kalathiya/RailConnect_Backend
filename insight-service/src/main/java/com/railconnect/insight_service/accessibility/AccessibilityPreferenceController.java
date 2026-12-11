package com.railconnect.insight_service.accessibility;

import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Accessibility preference endpoints (T24 / Notion Feature 14).
 * <p>
 * There is deliberately <b>no user id in the path</b>. The caller is taken from {@link UserContext},
 * so one passenger cannot read, edit or delete another's accessibility profile by changing a URL
 * segment. An accessibility profile is sensitive personal data, so making cross-user access
 * unrepresentable is worth more here than a conventional path shape.
 */
@RestController
@RequestMapping("/api/v1/me/accessibility")
public class AccessibilityPreferenceController {

    private final AccessibilityProfileService profileService;
    private final AccessibilityEvaluator evaluator;

    public AccessibilityPreferenceController(AccessibilityProfileService profileService,
                                             AccessibilityEvaluator evaluator) {
        this.profileService = profileService;
        this.evaluator = evaluator;
    }

    /** The caller's accessibility profile. */
    @GetMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<ProfileView>> get() {
        String caller = UserContext.getUserId();
        return profileService.find(caller)
                .map(entity -> ResponseEntity.ok(ApiResponse.success(toView(entity),
                        "Accessibility profile retrieved", CorrelationContext.getCorrelationId())))
                .orElseGet(() -> ResponseEntity.ok(ApiResponse.success(
                        new ProfileView(false, null, null, null, null, null, null, null, List.of()),
                        "No accessibility profile is stored", CorrelationContext.getCorrelationId())));
    }

    /** Creates or replaces the caller's profile. */
    @PutMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<ProfileView>> save(@Valid @RequestBody ProfileRequest request) {
        AccessibilityProfileEntity saved = profileService.save(UserContext.getUserId(),
                new AccessibilityProfileService.ProfileUpdate(
                        request.stepFreeRequired(), request.wheelchairSpaceRequired(),
                        request.assistanceRequired(), request.lowVisionSupport(),
                        request.hearingSupport(), request.notes(), request.consentGranted()));

        return ResponseEntity.ok(ApiResponse.success(toView(saved),
                "Accessibility profile saved", CorrelationContext.getCorrelationId()));
    }

    /**
     * Deletes the caller's profile.
     * <p>
     * A real delete: a passenger who withdraws their accessibility data is entitled to have it gone,
     * and a retained row is a retained record of a disability.
     */
    @DeleteMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<Void>> delete() {
        boolean removed = profileService.delete(UserContext.getUserId());
        String correlationId = CorrelationContext.getCorrelationId();

        if (!removed) {
            return ResponseEntity.status(404).body(ApiResponse.error("PROFILE_NOT_FOUND",
                    "No accessibility profile is stored for your account.", correlationId));
        }
        return ResponseEntity.ok(ApiResponse.success(null,
                "Accessibility profile deleted", correlationId));
    }

    /**
     * Evaluates the caller's stated needs against a set of stations.
     * <p>
     * Returns the assessment whether or not it passed, so the caller can show the passenger why a
     * journey was withheld rather than silently omitting it.
     */
    @GetMapping("/evaluate")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<AccessibilityEvaluator.Assessment>> evaluate(
            @RequestParam List<String> station) {

        Set<AccessibilityNeed> needs = profileService.needsFor(UserContext.getUserId());
        AccessibilityEvaluator.Assessment assessment = evaluator.assess(needs, station);

        return ResponseEntity.ok(ApiResponse.success(assessment,
                assessment.message(), CorrelationContext.getCorrelationId()));
    }

    private static ProfileView toView(AccessibilityProfileEntity entity) {
        return new ProfileView(
                entity.isConsentGranted(),
                entity.getStepFreeRequired(),
                entity.getWheelchairSpaceRequired(),
                entity.getAssistanceRequired(),
                entity.getLowVisionSupport(),
                entity.getHearingSupport(),
                entity.getNotes(),
                entity.getConsentVersion(),
                entity.statedNeeds().stream().map(Enum::name).sorted().toList());
    }

    /**
     * The caller's profile as returned to a client.
     * <p>
     * Each need is nullable: {@code null} means "not stated", which is deliberately different from
     * {@code false}.
     */
    public record ProfileView(boolean consentGranted, Boolean stepFreeRequired,
                              Boolean wheelchairSpaceRequired, Boolean assistanceRequired,
                              Boolean lowVisionSupport, Boolean hearingSupport, String notes,
                              String consentVersion, List<String> appliedNeeds) {
    }

    /** A profile update. The user id is never part of the body. */
    public record ProfileRequest(Boolean stepFreeRequired, Boolean wheelchairSpaceRequired,
                                 Boolean assistanceRequired, Boolean lowVisionSupport,
                                 Boolean hearingSupport, String notes,
                                 @NotNull Boolean consentGranted) {
    }
}
