package com.railconnect.insight_service.engagement.preference;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A user's engagement notification preferences.
 * <p>
 * The authoritative identity store is user-service; this row holds the engagement-specific settings
 * it does not model (per-topic opt-outs, quiet hours with a timezone, and the consent version).
 */
@Entity
@Table(name = "notification_preference")
@Getter
@Setter
@NoArgsConstructor
public class NotificationPreferenceEntity {

    @Id
    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "recommendations_enabled", nullable = false)
    private boolean recommendationsEnabled = true;

    /** Comma-separated trigger type names; text so a new trigger needs no migration. */
    @Column(name = "opted_out_categories", length = 500)
    private String optedOutCategories;

    @Column(name = "preferred_channel", length = 20, nullable = false)
    private String preferredChannel = "IN_APP";

    @Column(name = "push_enabled", nullable = false)
    private boolean pushEnabled = true;

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = true;

    @Column(name = "sms_enabled", nullable = false)
    private boolean smsEnabled = false;

    @Column(name = "quiet_hours_enabled", nullable = false)
    private boolean quietHoursEnabled = false;

    @Column(name = "quiet_start")
    private LocalTime quietStart;

    @Column(name = "quiet_end")
    private LocalTime quietEnd;

    /** IANA zone name, so quiet hours are evaluated in the user's local time across DST changes. */
    @Column(name = "quiet_zone", length = 60)
    private String quietZone;

    /** Comma-separated DayOfWeek names the window applies to. */
    @Column(name = "quiet_days", length = 30)
    private String quietDays;

    @Column(name = "consent_version", length = 20)
    private String consentVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /** The opted-out trigger types, parsed from storage. */
    public Set<String> optedOutSet() {
        if (optedOutCategories == null || optedOutCategories.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(optedOutCategories.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public void setOptedOutSet(Set<String> categories) {
        this.optedOutCategories = categories == null || categories.isEmpty()
                ? null
                : String.join(",", categories);
    }

    /**
     * The user's quiet hours.
     * <p>
     * An unparseable or missing zone yields disabled quiet hours rather than defaulting to UTC: a
     * wrong zone would suppress messages at the wrong time of day, which is worse than not
     * suppressing them at all.
     */
    public QuietHours toQuietHours() {
        ZoneId zone = parseZone(quietZone);
        if (!quietHoursEnabled || quietStart == null || quietEnd == null || zone == null) {
            return QuietHours.disabled(zone != null ? zone : ZoneId.of("UTC"));
        }
        return new QuietHours(quietStart, quietEnd, zone, parseDays(quietDays), true);
    }

    private static ZoneId parseZone(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ZoneId.of(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private static Set<java.time.DayOfWeek> parseDays(String value) {
        if (value == null || value.isBlank()) {
            // No days configured means every day, which is what a user setting 22:00-07:00 expects.
            return Set.of(java.time.DayOfWeek.values());
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> {
                    try {
                        return java.time.DayOfWeek.valueOf(s.toUpperCase());
                    } catch (Exception ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
    }

    public void setQuietDays(Set<java.time.DayOfWeek> days) {
        this.quietDays = days == null || days.isEmpty()
                ? null
                : days.stream().map(Enum::name).collect(Collectors.joining(","));
    }
}
