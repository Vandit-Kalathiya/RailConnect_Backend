package com.railconnect.insight_service.engagement.preference;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * A user's quiet hours, evaluated in their own timezone.
 * <p>
 * Quiet hours are stored as local wall-clock times plus a zone, not as UTC instants. A user who sets
 * 22:00–07:00 means 22:00 <em>where they are</em>, and that must keep meaning 22:00 across a daylight
 * saving transition. Storing UTC would silently shift their quiet window by an hour twice a year.
 *
 * @param start       local time quiet hours begin (inclusive)
 * @param end         local time quiet hours end (exclusive)
 * @param zoneId      the user's timezone; drives DST resolution
 * @param days        days the window applies to, interpreted as the day it <em>starts</em>
 * @param enabled     whether quiet hours are active
 */
public record QuietHours(LocalTime start, LocalTime end, ZoneId zoneId, Set<DayOfWeek> days,
                         boolean enabled) {

    /** The default when a user has not configured quiet hours: disabled, so nothing is suppressed. */
    public static QuietHours disabled(ZoneId zoneId) {
        return new QuietHours(null, null, zoneId, Set.of(), false);
    }

    /**
     * Whether {@code instant} falls inside the quiet window.
     * <p>
     * The instant is converted to the user's zone first, so the comparison is against their local
     * clock and therefore stays correct across DST changes.
     * <p>
     * A window whose end is before its start wraps past midnight (22:00–07:00), so the day check uses
     * the day the window <em>started</em>: at 01:00 on Tuesday, a Monday-started window is still in
     * effect.
     */
    public boolean covers(java.time.Instant instant) {
        if (!enabled || start == null || end == null || zoneId == null) {
            return false;
        }
        ZonedDateTime local = instant.atZone(zoneId);
        LocalTime now = local.toLocalTime();

        if (start.equals(end)) {
            // A zero-length window covers nothing; treating it as all-day would silently mute a user.
            return false;
        }

        if (start.isBefore(end)) {
            // Same-day window, e.g. 13:00-15:00.
            return days.contains(local.getDayOfWeek()) && !now.isBefore(start) && now.isBefore(end);
        }

        // Overnight window, e.g. 22:00-07:00.
        if (!now.isBefore(start)) {
            // Evening portion: the window started today.
            return days.contains(local.getDayOfWeek());
        }
        if (now.isBefore(end)) {
            // Morning portion: the window started yesterday.
            return days.contains(local.getDayOfWeek().minus(1));
        }
        return false;
    }
}
