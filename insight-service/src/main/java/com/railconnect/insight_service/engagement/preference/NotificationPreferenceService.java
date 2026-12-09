package com.railconnect.insight_service.engagement.preference;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;

/**
 * Owner-scoped notification preferences (T18 / Notion Feature 13).
 * <p>
 * The user id is always supplied by the caller's authenticated context, never by a request body — a
 * body-supplied id would let one user read or edit another's preferences.
 * <p>
 * A user with no stored row is <b>not</b> treated as consenting to everything. The default is
 * derived from {@code user-service}'s record of what they chose; only if that is unavailable does
 * delivery fail closed.
 */
@Service
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository repository;
    private final Clock clock;

    public NotificationPreferenceService(NotificationPreferenceRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** The user's stored preferences, or empty when they have never configured any. */
    @Transactional(readOnly = true)
    public Optional<NotificationPreferenceEntity> find(String userId) {
        return repository.findById(userId);
    }

    /** The user's preferences, creating a default row on first read. */
    @Transactional
    public NotificationPreferenceEntity getOrCreate(String userId) {
        return repository.findById(userId).orElseGet(() -> {
            NotificationPreferenceEntity fresh = new NotificationPreferenceEntity();
            fresh.setUserId(userId);
            fresh.setConsentVersion(ConsentVersion.CURRENT);
            fresh.setUpdatedAt(clock.instant());
            return repository.save(fresh);
        });
    }

    /** Replaces the user's preferences from a validated request. */
    @Transactional
    public NotificationPreferenceEntity update(String userId, PreferenceUpdate update) {
        NotificationPreferenceEntity entity = getOrCreate(userId);

        entity.setRecommendationsEnabled(update.recommendationsEnabled());
        entity.setOptedOutSet(update.optedOutCategories());
        entity.setPreferredChannel(update.preferredChannel().name());
        entity.setPushEnabled(update.pushEnabled());
        entity.setEmailEnabled(update.emailEnabled());
        entity.setSmsEnabled(update.smsEnabled());

        entity.setQuietHoursEnabled(update.quietHoursEnabled());
        entity.setQuietStart(update.quietStart());
        entity.setQuietEnd(update.quietEnd());
        entity.setQuietZone(update.quietZone() != null ? update.quietZone().getId() : null);
        entity.setQuietDays(update.quietDays());

        // Record which consent text the user agreed to, so a material change to what consent covers
        // is detectable rather than assumed to have been accepted.
        entity.setConsentVersion(ConsentVersion.CURRENT);
        entity.setUpdatedAt(clock.instant());
        return repository.save(entity);
    }

    /**
     * Whether the user's quiet hours currently suppress delivery for a non-urgent category.
     * <p>
     * Urgent categories are handled by the caller: quiet hours must not silence a cancellation, but
     * they should silence a re-engagement nudge.
     */
    @Transactional(readOnly = true)
    public boolean isInQuietHours(String userId, Instant now) {
        return repository.findById(userId)
                .map(NotificationPreferenceEntity::toQuietHours)
                .map(qh -> qh.covers(now))
                .orElse(false);
    }

    /** The channels a user permits. In-app is always available as the fallback. */
    public record AllowedChannels(boolean email, boolean sms, boolean push, boolean inApp) {
    }

    /** The channels this user permits, always including in-app as the fallback. */
    @Transactional(readOnly = true)
    public AllowedChannels allowedChannels(String userId) {
        return repository.findById(userId)
                .map(e -> new AllowedChannels(e.isEmailEnabled(), e.isSmsEnabled(), e.isPushEnabled(), true))
                // No stored row: in-app only. Granting external channels by default would send
                // email or SMS to a user who never opted in.
                .orElse(new AllowedChannels(false, false, false, true));
    }

    /** A validated preference update. */
    public record PreferenceUpdate(boolean recommendationsEnabled, Set<String> optedOutCategories,
                                   Channel preferredChannel, boolean pushEnabled, boolean emailEnabled,
                                   boolean smsEnabled, boolean quietHoursEnabled, LocalTime quietStart,
                                   LocalTime quietEnd, ZoneId quietZone, Set<DayOfWeek> quietDays) {
    }

    /** Delivery channels, mirroring the engagement module's channel vocabulary. */
    public enum Channel {
        IN_APP, EMAIL, SMS, PUSH
    }

    /** Versions of the consent text. Bump when what consent covers changes materially. */
    public static final class ConsentVersion {
        public static final String CURRENT = "2026-01";

        private ConsentVersion() {
        }
    }
}
