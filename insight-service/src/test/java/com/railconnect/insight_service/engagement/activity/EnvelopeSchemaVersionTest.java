package com.railconnect.insight_service.engagement.activity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies envelope schema-version negotiation.
 * <p>
 * The regression this guards against: a producer emitting a newer envelope shape had its events read
 * as the current format, so fields were silently missing or misread and the projections were quietly
 * wrong. An explicitly refused event is far better than a confidently misread one.
 */
class EnvelopeSchemaVersionTest {

    @Test
    void currentVersionIsSupported() {
        assertTrue(EnvelopeSchemaVersion.isSupported("1.0"));
    }

    @Test
    void absentVersionIsTreatedAsTheOriginalFormat() {
        // Producers that predate versioning omitted the field entirely.
        assertTrue(EnvelopeSchemaVersion.isSupported(null));
        assertTrue(EnvelopeSchemaVersion.isSupported(""));
        assertTrue(EnvelopeSchemaVersion.isSupported("   "));
    }

    @Test
    void aNewerMajorVersionIsRefused() {
        // The producer is ahead of this deployment: it may have added required fields or changed
        // meaning, so guessing would corrupt the projection.
        assertFalse(EnvelopeSchemaVersion.isSupported("2.0"));
        assertFalse(EnvelopeSchemaVersion.isSupported("3.1"));
        assertFalse(EnvelopeSchemaVersion.isSupported("99.0"));
    }

    @Test
    void unrecognisedVersionsAreRefused() {
        assertFalse(EnvelopeSchemaVersion.isSupported("v1"));
        assertFalse(EnvelopeSchemaVersion.isSupported("one"));
        assertFalse(EnvelopeSchemaVersion.isSupported("0.9"), "an unknown older version is not assumed compatible");
    }

    @Test
    void aNewerMinorVersionIsAlsoRefused() {
        // Matching is exact, not "same major". An unverified minor bump might have changed a field's
        // meaning, and the whole point of this class is that a refused event beats a misread one.
        assertFalse(EnvelopeSchemaVersion.isSupported("1.1"));
        assertFalse(EnvelopeSchemaVersion.isSupported("1.99"));
    }

    @Test
    void surroundingWhitespaceIsTolerated() {
        assertTrue(EnvelopeSchemaVersion.isSupported(" 1.0 "));
    }

    @Test
    void currentVersionConstantMatchesWhatProducersEmit() {
        assertTrue(EnvelopeSchemaVersion.isSupported(EnvelopeSchemaVersion.CURRENT_VERSION));
    }
}
