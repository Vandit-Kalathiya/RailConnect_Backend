package com.railconnect.insight_service.engagement.preference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies quiet-hours evaluation, especially across daylight-saving transitions.
 * <p>
 * The property under test: a user who sets 22:00–07:00 means 22:00 <em>where they are</em>, and that
 * keeps meaning 22:00 after a DST shift. Storing or comparing in UTC would silently move their quiet
 * window by an hour twice a year.
 */
@DisplayName("Quiet hours")
class QuietHoursTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    private QuietHours overnight(ZoneId zone, Set<DayOfWeek> days) {
        return new QuietHours(LocalTime.of(22, 0), LocalTime.of(7, 0), zone, days, true);
    }

    @Test
    @DisplayName("a disabled window covers nothing")
    void disabledCoversNothing() {
        QuietHours disabled = QuietHours.disabled(LONDON);

        // Any instant at all: a disabled window must never suppress.
        assertFalse(disabled.covers(Instant.parse("2026-12-09T23:00:00Z")));
    }

    @Test
    @DisplayName("an overnight window covers both sides of midnight")
    void overnightWindowCoversBothSidesOfMidnight() {
        QuietHours qh = overnight(KOLKATA, Set.of(DayOfWeek.values()));

        // 23:00 and 02:00 IST.
        assertTrue(qh.covers(Instant.parse("2026-12-09T17:30:00Z")));
        assertTrue(qh.covers(Instant.parse("2026-12-09T20:30:00Z")));
        // 12:00 IST is outside.
        assertFalse(qh.covers(Instant.parse("2026-12-09T06:30:00Z")));
    }

    @Test
    @DisplayName("the boundary is inclusive at the start and exclusive at the end")
    void boundariesAreHalfOpen() {
        QuietHours qh = overnight(KOLKATA, Set.of(DayOfWeek.values()));

        // Exactly 22:00 IST -> inside.
        assertTrue(qh.covers(Instant.parse("2026-12-09T16:30:00Z")));
        // Exactly 07:00 IST -> outside, so the window ends when the user wakes.
        assertFalse(qh.covers(Instant.parse("2026-12-10T01:30:00Z")));
    }

    @Test
    @DisplayName("quiet hours survive a DST transition")
    void quietHoursSurviveDstTransition() {
        // London moves from BST (UTC+1) to GMT (UTC) on 2026-10-25.
        QuietHours qh = overnight(LONDON, Set.of(DayOfWeek.values()));

        // 23:00 local the night before the change (BST, UTC+1) -> 22:00Z.
        assertTrue(qh.covers(Instant.parse("2026-10-24T22:00:00Z")));

        // 23:00 local the night after the change (GMT, UTC+0) -> 23:00Z. Same wall-clock time, a
        // different UTC instant; the user's window must still cover it.
        assertTrue(qh.covers(Instant.parse("2026-10-25T23:00:00Z")),
                "a UTC comparison would have moved the user's quiet window by an hour");

        // And 12:00 local remains outside on both sides of the transition.
        assertFalse(qh.covers(Instant.parse("2026-10-24T11:00:00Z")));
        assertFalse(qh.covers(Instant.parse("2026-10-25T12:00:00Z")));
    }

    @Test
    @DisplayName("a same-day window does not wrap")
    void sameDayWindowDoesNotWrap() {
        QuietHours nap = new QuietHours(LocalTime.of(13, 0), LocalTime.of(15, 0), KOLKATA,
                Set.of(DayOfWeek.values()), true);

        assertTrue(nap.covers(Instant.parse("2026-12-09T08:00:00Z")));   // 13:30 IST
        assertFalse(nap.covers(Instant.parse("2026-12-09T16:00:00Z")));  // 21:30 IST
        assertFalse(nap.covers(Instant.parse("2026-12-09T02:00:00Z")));  // 07:30 IST
    }

    @Test
    @DisplayName("a zero-length window covers nothing rather than everything")
    void zeroLengthWindowCoversNothing() {
        QuietHours empty = new QuietHours(LocalTime.of(9, 0), LocalTime.of(9, 0), KOLKATA,
                Set.of(DayOfWeek.values()), true);

        // Treating start == end as all-day would silently mute the user entirely.
        assertFalse(empty.covers(Instant.parse("2026-12-09T03:30:00Z")));
    }

    @Test
    @DisplayName("the day check uses the day the window started")
    void dayCheckUsesWindowStartDay() {
        // Only Monday is quiet. 01:00 Tuesday is inside a window that began Monday 22:00.
        QuietHours mondayOnly = overnight(KOLKATA, Set.of(DayOfWeek.MONDAY));

        // 2026-12-07 is a Monday. 23:00 IST Monday -> inside.
        assertTrue(mondayOnly.covers(Instant.parse("2026-12-07T17:30:00Z")));
        // 01:00 IST Tuesday -> still inside, because the window started Monday.
        assertTrue(mondayOnly.covers(Instant.parse("2026-12-07T19:30:00Z")),
                "the morning portion belongs to the day the window started");
        // 23:00 IST Tuesday -> outside, because Tuesday is not selected.
        assertFalse(mondayOnly.covers(Instant.parse("2026-12-08T17:30:00Z")));
    }
}
