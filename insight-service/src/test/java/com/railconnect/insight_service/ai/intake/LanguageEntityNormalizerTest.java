package com.railconnect.insight_service.ai.intake;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies entity preservation through normalization.
 * <p>
 * The property under test: normalizing multilingual and Hinglish text must not damage the parts that
 * are identifiers rather than language. Folding case or stripping punctuation across the whole string
 * would corrupt a station code, a train number, or a PNR — and a corrupted identifier produces a
 * confident answer about the wrong train.
 */
@DisplayName("Language entity normalizer")
class LanguageEntityNormalizerTest {

    private final LanguageEntityNormalizer normalizer = new LanguageEntityNormalizer();

    // ------------------------------------------------------------ entity preservation

    @Test
    @DisplayName("a station code survives normalization with its case intact")
    void stationCodeSurvivesNormalization() {
        // A code is a key, not a word. Lowercasing it would make it unusable for a lookup.
        var result = normalizer.normalize("trains from NDLS to MMCT tomorrow");

        assertTrue(result.text().contains("NDLS"), "was: " + result.text());
        assertTrue(result.text().contains("MMCT"), "was: " + result.text());
        assertEquals("NDLS", result.first(LanguageEntityNormalizer.EntityType.STATION_CODE)
                .orElseThrow().value());
    }

    @Test
    @DisplayName("a train number survives normalization")
    void trainNumberSurvivesNormalization() {
        var result = normalizer.normalize("Where is train 12951 right now?");

        assertTrue(result.text().contains("12951"), "was: " + result.text());
        assertEquals("12951", result.first(LanguageEntityNormalizer.EntityType.TRAIN_NUMBER)
                .orElseThrow().value());
    }

    @Test
    @DisplayName("a 10-digit PNR is not misread as a train number")
    void pnrIsNotMisreadAsTrainNumber() {
        var result = normalizer.normalize("PNR 2849102847 status please");

        var pnr = result.first(LanguageEntityNormalizer.EntityType.PNR).orElseThrow();
        assertEquals("2849102847", pnr.value());
        // Without matching PNR first, this would also be reported as a train number.
        assertEquals(1, result.entities().size(), "the PNR must be one entity, not two overlapping ones");
    }

    @Test
    @DisplayName("Hinglish text normalizes while its identifiers survive")
    void hinglishPreservesIdentifiers() {
        // Real passenger phrasing: mixed script, colloquial, with an identifier embedded.
        var result = normalizer.normalize("bhai train NDLS se 12951 kab aayegi?");

        assertTrue(result.text().contains("NDLS"), "was: " + result.text());
        assertTrue(result.text().contains("12951"), "was: " + result.text());
        // The surrounding words are normalized.
        assertTrue(result.text().contains("bhai"), "was: " + result.text());
        assertFalse(result.text().contains("?"), "punctuation is collapsed in free text");
    }

    @Test
    @DisplayName("multiple identifiers are all preserved")
    void multipleIdentifiersArePreserved() {
        var result = normalizer.normalize("NDLS to BCT on train 12002, PNR 1234567890");

        // Four real identifiers: two station codes, a train number and a PNR. The word "PNR" itself
        // is correctly NOT treated as a station code.
        assertEquals(4, result.entities().size(), "was: " + result.entities());
        assertTrue(result.text().contains("NDLS"));
        assertTrue(result.text().contains("BCT"));
        assertTrue(result.text().contains("12002"));
        assertTrue(result.text().contains("1234567890"));
    }

    @Test
    @DisplayName("a repeated identifier is preserved in every position")
    void repeatedIdentifierIsPreservedEverywhere() {
        // A naive replace would collapse both occurrences into one placeholder and lose the second.
        var result = normalizer.normalize("NDLS to NDLS?");

        assertEquals(2, result.entities().size());
        long count = result.text().split("NDLS", -1).length - 1;
        assertEquals(2, count, "both occurrences must survive: " + result.text());
    }

    // ------------------------------------------------------------ normalization

    @Test
    @DisplayName("case and whitespace are normalized in free text")
    void caseAndWhitespaceAreNormalized() {
        var result = normalizer.normalize("WHAT   is   the   baggage   allowance");

        assertEquals("what is the baggage allowance", result.text());
    }

    @Test
    @DisplayName("the same input normalizes identically every time")
    void normalizationIsStable() {
        assertEquals(normalizer.normalize("Trains from NDLS").text(),
                normalizer.normalize("Trains from NDLS").text());
    }

    @Test
    @DisplayName("trivially different phrasings normalize to the same text")
    void trivialDifferencesCollapse() {
        assertEquals(normalizer.normalize("Baggage allowance?").text(),
                normalizer.normalize("baggage allowance!").text());
    }

    @Test
    @DisplayName("null and blank input normalize to empty without throwing")
    void nullAndBlankAreHandled() {
        assertEquals("", normalizer.normalize(null).text());
        assertEquals("", normalizer.normalize("   ").text());
        assertTrue(normalizer.normalize(null).entities().isEmpty());
    }

    // ------------------------------------------------------------ masking

    @Test
    @DisplayName("a PNR is masked down to its last four digits")
    void pnrIsMasked() {
        // A PNR identifies a booking, so it must not be logged or sent to a model in full.
        assertEquals("******2847", LanguageEntityNormalizer.maskPnr("2849102847"));
        assertEquals("****", LanguageEntityNormalizer.maskPnr("123"));
        assertEquals("****", LanguageEntityNormalizer.maskPnr(null));
    }

    @Test
    @DisplayName("every PNR in a string is masked")
    void everyPnrIsMasked() {
        String masked = LanguageEntityNormalizer.maskAllPnrs(
                "First 2849102847 and second 1234567890");

        assertFalse(masked.contains("2849102847"));
        assertFalse(masked.contains("1234567890"));
        assertTrue(masked.contains("2847"), "the last four digits remain recognisable to the owner");
    }

    @Test
    @DisplayName("masking leaves non-PNR content untouched")
    void maskingLeavesOtherContentUntouched() {
        String masked = LanguageEntityNormalizer.maskAllPnrs("Train 12951 from NDLS");

        // A train number is not a PNR and must not be masked.
        assertTrue(masked.contains("12951"));
        assertTrue(masked.contains("NDLS"));
    }

    @Test
    @DisplayName("a short number is not treated as a PNR")
    void shortNumberIsNotAPnr() {
        assertTrue(LanguageEntityNormalizer.maskAllPnrs("train 12951").contains("12951"));
    }

    // ------------------------------------------------------------ entity extraction

    @Test
    @DisplayName("entities are returned in order of appearance")
    void entitiesAreOrdered() {
        var result = normalizer.normalize("12951 from NDLS to MMCT");

        var starts = result.entities().stream().map(LanguageEntityNormalizer.Entity::start).toList();
        for (int i = 1; i < starts.size(); i++) {
            assertTrue(starts.get(i) > starts.get(i - 1), "entities must be ordered");
        }
    }

    @Test
    @DisplayName("a lowercase word is not mistaken for a station code")
    void lowercaseIsNotAStationCode() {
        // Station codes are conventionally uppercase; treating every short word as one would make
        // "the", "and" and "from" look like stations.
        var result = normalizer.normalize("the train and the station");

        assertTrue(result.entities().isEmpty(), "was: " + result.entities());
    }

    @Test
    @DisplayName("a 3-digit number is not treated as a train number")
    void threeDigitNumberIsNotATrainNumber() {
        assertTrue(normalizer.extractEntities("platform 3").isEmpty());
    }

    @Test
    @DisplayName("a 6-digit number is not treated as a train number")
    void sixDigitNumberIsNotATrainNumber() {
        // It is also not a PNR (10 digits), so it is unpreserved numeric text.
        assertTrue(normalizer.extractEntities("code 123456").isEmpty());
    }

    @Test
    @DisplayName("extraction on blank input yields nothing")
    void extractionOnBlankYieldsNothing() {
        assertTrue(normalizer.extractEntities(null).isEmpty());
        assertTrue(normalizer.extractEntities("").isEmpty());
    }
}
