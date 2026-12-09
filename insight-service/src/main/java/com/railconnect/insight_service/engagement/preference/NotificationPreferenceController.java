package com.railconnect.insight_service.engagement.preference;

import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;

/**
 * Notification preference endpoints (T18 / Notion Feature 13).
 * <p>
 * There is deliberately <b>no user id in the path</b>. The caller is taken from {@link UserContext},
 * so one user cannot read or modify another's preferences by changing a URL segment. An endpoint
 * shaped {@code /users/{userId}/preferences} would require a separate ownership check that is easy to
 * forget; this shape makes the vulnerability unrepresentable.
 */
@RestController
@RequestMapping("/api/v1/me/notification-preferences")
public class NotificationPreferenceController {

    private final NotificationPreferenceService service;

    public NotificationPreferenceController(NotificationPreferenceService service) {
        this.service = service;
    }

    /** The caller's preferences. */
    @GetMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<PreferenceView>> get() {
        NotificationPreferenceEntity entity = service.getOrCreate(UserContext.getUserId());
        return ResponseEntity.ok(ApiResponse.success(toView(entity),
                "Notification preferences retrieved", CorrelationContext.getCorrelationId()));
    }

    /** Replaces the caller's preferences. */
    @PutMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<PreferenceView>> update(
            @Valid @RequestBody PreferenceRequest request) {

        NotificationPreferenceService.PreferenceUpdate update =
                new NotificationPreferenceService.PreferenceUpdate(
                        request.recommendationsEnabled(),
                        request.optedOutCategories() != null ? request.optedOutCategories() : Set.of(),
                        request.preferredChannel(),
                        request.pushEnabled(),
                        request.emailEnabled(),
                        request.smsEnabled(),
                        request.quietHoursEnabled(),
                        request.quietStart(),
                        request.quietEnd(),
                        parseZone(request.quietZone()),
                        request.quietDays() != null ? request.quietDays() : Set.of());

        NotificationPreferenceEntity saved = service.update(UserContext.getUserId(), update);
        return ResponseEntity.ok(ApiResponse.success(toView(saved),
                "Notification preferences updated", CorrelationContext.getCorrelationId()));
    }

    private static PreferenceView toView(NotificationPreferenceEntity entity) {
        return new PreferenceView(
                entity.isRecommendationsEnabled(),
                entity.optedOutSet(),
                entity.getPreferredChannel(),
                entity.isPushEnabled(),
                entity.isEmailEnabled(),
                entity.isSmsEnabled(),
                entity.isQuietHoursEnabled(),
                entity.getQuietStart(),
                entity.getQuietEnd(),
                entity.getQuietZone(),
                entity.getQuietDays(),
                entity.getConsentVersion());
    }

    /**
     * Parses a timezone name.
     *
     * @return the zone, or null when absent. An unparseable zone is rejected by validation rather
     *         than silently defaulted to UTC, which would suppress messages at the wrong time of day.
     */
    private static ZoneId parseZone(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return ZoneId.of(value);
    }

    /** The caller's preferences as returned to a client. */
    public record PreferenceView(boolean recommendationsEnabled, Set<String> optedOutCategories,
                                 String preferredChannel, boolean pushEnabled, boolean emailEnabled,
                                 boolean smsEnabled, boolean quietHoursEnabled, LocalTime quietStart,
                                 LocalTime quietEnd, String quietZone, String quietDays,
                                 String consentVersion) {
    }

    /** A preference update. The user id is never part of the body. */
    public record PreferenceRequest(
            boolean recommendationsEnabled,
            Set<String> optedOutCategories,
            @NotNull NotificationPreferenceService.Channel preferredChannel,
            boolean pushEnabled,
            boolean emailEnabled,
            boolean smsEnabled,
            boolean quietHoursEnabled,
            LocalTime quietStart,
            LocalTime quietEnd,
            String quietZone,
            Set<DayOfWeek> quietDays) {
    }
}
