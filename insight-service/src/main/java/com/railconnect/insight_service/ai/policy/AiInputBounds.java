package com.railconnect.insight_service.ai.policy;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validates user-supplied tool arguments before they reach a downstream service.
 * <p>
 * The model chooses these values, so they are untrusted input: a hallucinated station code or a
 * date in the wrong format would otherwise become a malformed outbound request. Rejecting them here
 * produces a clear message instead of a confusing downstream failure.
 * <p>
 * Validation is deliberately strict and local. It never attempts to "fix up" a bad value, because a
 * silently corrected station code could point at a different real station than the user meant.
 */
public final class AiInputBounds {

    /** Indian Railways station codes are 2-10 uppercase alphanumeric characters (e.g. NDLS, MMCT, GTL). */
    private static final Pattern STATION_CODE = Pattern.compile("^[A-Z][A-Z0-9]{1,9}$");

    /** Travel classes recognised by the catalog service. */
    private static final java.util.Set<String> TRAVEL_CLASSES =
            java.util.Set.of("1A", "2A", "3A", "3E", "SL", "CC", "2S", "EC", "FC");

    /** Upper bound on results a single tool may request. */
    public static final int MAX_RESULTS = 20;

    /** How far ahead a travel date may be. */
    private static final int MAX_DAYS_AHEAD = 120;

    /** PNRs are exactly 10 digits. */
    private static final Pattern PNR = Pattern.compile("^\\d{10}$");

    private AiInputBounds() {
    }

    /** @return null when valid, otherwise a user-safe explanation. */
    public static String validateStationCode(String code) {
        if (code == null || code.isBlank()) {
            return "A station code is required.";
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (!STATION_CODE.matcher(normalized).matches()) {
            return "'" + code + "' is not a valid station code. Use a 2-10 character code such as NDLS.";
        }
        return null;
    }

    /** @return null when valid, otherwise a user-safe explanation. */
    public static String validateTravelDate(String date) {
        if (date == null || date.isBlank()) {
            return "A travel date is required.";
        }
        LocalDate parsed;
        try {
            parsed = LocalDate.parse(date.trim());
        } catch (DateTimeParseException ex) {
            return "'" + date + "' is not a valid date. Use the format yyyy-MM-dd.";
        }
        LocalDate today = LocalDate.now();
        if (parsed.isBefore(today)) {
            return "Travel dates cannot be in the past.";
        }
        if (parsed.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            return "Travel dates more than " + MAX_DAYS_AHEAD + " days ahead are not available.";
        }
        return null;
    }

    /** @return null when valid, otherwise a user-safe explanation. */
    public static String validateTravelClass(String travelClass) {
        if (travelClass == null || travelClass.isBlank()) {
            return "A travel class is required.";
        }
        if (!TRAVEL_CLASSES.contains(travelClass.trim().toUpperCase(Locale.ROOT))) {
            return "'" + travelClass + "' is not a recognised travel class.";
        }
        return null;
    }

    /** @return null when valid, otherwise a user-safe explanation. */
    public static String validatePnr(String pnr) {
        if (pnr == null || pnr.isBlank()) {
            return "A PNR number is required.";
        }
        if (!PNR.matcher(pnr.trim()).matches()) {
            return "A PNR must be exactly 10 digits.";
        }
        return null;
    }

    /** @return null when valid, otherwise a user-safe explanation. */
    public static String validateMaxResults(Integer maxResults) {
        if (maxResults == null) {
            return null;
        }
        if (maxResults < 1 || maxResults > MAX_RESULTS) {
            return "The number of results must be between 1 and " + MAX_RESULTS + ".";
        }
        return null;
    }

    /** Clamps a requested result count into the permitted range. */
    public static int clampMaxResults(Integer requested, int fallback) {
        if (requested == null) {
            return fallback;
        }
        return Math.max(1, Math.min(MAX_RESULTS, requested));
    }
}
