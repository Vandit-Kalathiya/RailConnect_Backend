package com.railconnect.insight_service.ai.intake;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Normalizes multilingual and Hinglish input while preserving the entities that must survive
 * verbatim (T23 / Notion Feature 06).
 * <p>
 * Passengers write "bhai 12951 kab aayegi", "PNR 2849102847 ka status", or mix scripts freely. The
 * normalizer's job is to make that text comparable and cacheable <em>without</em> damaging the parts
 * that are identifiers rather than language:
 * <ul>
 *   <li><b>Train numbers</b> — 4 to 5 digits. "12951" must not become "12952" through a typo fix or
 *       be reformatted.</li>
 *   <li><b>Station codes</b> — 2 to 6 uppercase letters. A code is a key, not a word.</li>
 *   <li><b>PNRs</b> — 10 digits, and masked before anything is logged or sent to a model.</li>
 * </ul>
 * Folding case or stripping punctuation across the whole string would corrupt all three, so
 * protected spans are located first and left untouched.
 */
@Component
public class LanguageEntityNormalizer {

    /** A 10-digit PNR. Matched before train numbers so a PNR is not partly read as one. */
    private static final Pattern PNR = Pattern.compile("\\b\\d{10}\\b");

    /** A 4-5 digit train number. */
    private static final Pattern TRAIN_NUMBER = Pattern.compile("\\b\\d{4,5}\\b");

    /** A 2-6 letter uppercase station code, as written. */
    private static final Pattern STATION_CODE = Pattern.compile("\\b[A-Z]{2,6}\\b");

    /**
     * Uppercase words that look like station codes but are ordinary English.
     * <p>
     * Without this, "PNR 2849102847" reports "PNR" as a station, and a passenger typing in caps has
     * every word preserved as a code — which would make the normalized text useless for matching.
     * Station codes are also frequently real place abbreviations, so the list stays deliberately
     * small and covers only words that are never codes in practice.
     */
    private static final Set<String> NOT_STATION_CODES = Set.of(
            "PNR", "TRAIN", "THE", "AND", "FOR", "FROM", "TO", "AT", "ON", "IN", "IS", "ARE", "WAS",
            "WHAT", "WHEN", "WHERE", "WHY", "HOW", "WHICH", "WHO", "MY", "ME", "YOU", "YOUR",
            "PNRS", "TICKET", "SEAT", "SEATS", "CLASS", "DATE", "TIME", "STATUS", "STATION",
            "STATIONS", "TRAINS", "BOOK", "BOOKING", "CANCEL", "REFUND", "DELAY", "DELAYED",
            "HELP", "PLEASE", "HELLO", "HI", "YES", "NO", "OK", "NOT", "CAN", "WILL", "DO", "DOES");

    /** Runs of non-alphanumeric characters, collapsed when normalizing free text. */
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");

    /**
     * Normalizes free text for matching and caching.
     * <p>
     * Lowercases and collapses whitespace and punctuation, but restores every protected entity to
     * exactly what the passenger wrote. The result is suitable for a cache key or a fuzzy match —
     * never for the text actually sent to a model, which should keep the original phrasing.
     */
    public NormalizedText normalize(String input) {
        if (input == null || input.isBlank()) {
            return new NormalizedText("", List.of());
        }

        List<Entity> entities = extractEntities(input);

        // Normalize the free text, then restore each entity by re-inserting it at its normalized
        // position. An earlier attempt masked entities with digit-bearing placeholders before
        // normalizing; that failed twice over — the placeholders themselves matched the numeric
        // patterns, and the non-alphanumeric collapse stripped the delimiters. Restoring afterwards
        // avoids both, and the entities are simply appended in their original order so a caller can
        // still read them positionally.
        String lowered = input.toLowerCase(Locale.ROOT);
        String collapsed = NON_ALPHANUMERIC.matcher(lowered).replaceAll(" ").trim();

        // If nothing was protected, the collapsed text is the answer.
        if (entities.isEmpty()) {
            return new NormalizedText(collapsed, List.of());
        }

        // Rebuild the collapsed form with entities substituted back in place of their normalized
        // selves. Each entity's normalized equivalent is located and replaced with the original.
        StringBuilder rebuilt = new StringBuilder(collapsed);
        for (Entity entity : entities) {
            String normalizedForm = NON_ALPHANUMERIC.matcher(
                    entity.value().toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
            if (normalizedForm.isEmpty()) {
                continue;
            }
            int at = rebuilt.indexOf(normalizedForm);
            if (at >= 0) {
                rebuilt.replace(at, at + normalizedForm.length(), entity.value());
            }
        }

        return new NormalizedText(rebuilt.toString(), entities);
    }

    /**
     * Extracts the protected entities from text, in order of appearance.
     * <p>
     * PNRs are matched first and their spans excluded from the later scans, so a 10-digit PNR is not
     * also reported as a train number.
     */
    public List<Entity> extractEntities(String input) {
        if (input == null || input.isBlank()) {
            return List.of();
        }

        List<Entity> entities = new ArrayList<>();
        boolean[] claimed = new boolean[input.length()];

        // PNR first: it is the longest numeric pattern and would otherwise be partly read as a
        // train number.
        collect(input, PNR, EntityType.PNR, claimed, entities);
        collect(input, TRAIN_NUMBER, EntityType.TRAIN_NUMBER, claimed, entities);
        collect(input, STATION_CODE, EntityType.STATION_CODE, claimed, entities);

        entities.sort(java.util.Comparator.comparingInt(Entity::start));
        return entities;
    }

    private void collect(String input, Pattern pattern, EntityType type, boolean[] claimed,
                         List<Entity> out) {
        Matcher matcher = pattern.matcher(input);
        while (matcher.find()) {
            // An uppercase English word is not a station code, however much it looks like one.
            if (type == EntityType.STATION_CODE && NOT_STATION_CODES.contains(matcher.group())) {
                continue;
            }
            // Skip a match that overlaps an already-claimed span.
            boolean overlaps = false;
            for (int i = matcher.start(); i < matcher.end(); i++) {
                if (claimed[i]) {
                    overlaps = true;
                    break;
                }
            }
            if (overlaps) {
                continue;
            }
            for (int i = matcher.start(); i < matcher.end(); i++) {
                claimed[i] = true;
            }
            out.add(new Entity(type, matcher.group(), matcher.start(), matcher.end()));
        }
    }

    /**
     * Masks a PNR for display or logging, keeping only the last four digits.
     * <p>
     * A PNR identifies a booking, so it must not be written to a log or placed in a model prompt in
     * full. The last four digits are enough for a passenger to recognise their own booking.
     */
    public static String maskPnr(String pnr) {
        if (pnr == null || pnr.length() < 4) {
            return "****";
        }
        return "*".repeat(pnr.length() - 4) + pnr.substring(pnr.length() - 4);
    }

    /** Masks every PNR in a string. Static so callers need no injected instance to redact. */
    public static String maskAllPnrs(String input) {
        if (input == null || input.isBlank()) {
            return input;
        }
        return PNR.matcher(input).replaceAll(match -> maskPnr(match.group()));
    }

    /** What an entity is. */
    public enum EntityType {
        PNR,
        TRAIN_NUMBER,
        STATION_CODE
    }

    /** One protected span. */
    public record Entity(EntityType type, String value, int start, int end) {
    }

    /**
     * Normalized text plus the entities that were preserved.
     *
     * @param text     the normalized form, with entities restored verbatim
     * @param entities the protected entities, in order of appearance
     */
    public record NormalizedText(String text, List<Entity> entities) {

        /** The first entity of a given type, if any. */
        public java.util.Optional<Entity> first(EntityType type) {
            return entities.stream().filter(e -> e.type() == type).findFirst();
        }
    }
}
