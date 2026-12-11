package com.railconnect.insight_service.ai.intake;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies document intake gating.
 * <p>
 * The property that matters: extracted fields are {@code UNVERIFIED} and cannot be acted on until
 * the passenger confirms them <em>and</em> they match the authoritative booking. That rule is not
 * about extraction quality — it applies to any extraction, because a mis-read train number produces
 * a confident answer about the wrong journey.
 */
@DisplayName("Document extraction")
class DocumentExtractionServiceTest {

    private IntakeProperties properties;
    private DocumentExtractionService service;

    @BeforeEach
    void setUp() {
        properties = new IntakeProperties();
        service = new DocumentExtractionService(properties);
    }

    // ------------------------------------------------------------ unverified by default

    @Test
    @DisplayName("extracted text is marked UNVERIFIED")
    void extractionIsUnverified() {
        var result = service.accept("Train 12951 from NDLS", "ocr");

        assertTrue(result.accepted());
        assertEquals(DocumentExtractionService.VerificationStatus.UNVERIFIED, result.status());
    }

    @Test
    @DisplayName("an UNVERIFIED extraction is not actionable")
    void unverifiedIsNotActionable() {
        var result = service.accept("Train 12951", "ocr");

        // A suggestion the passenger has not accepted must not be used to answer or act.
        assertFalse(result.isActionable());
        assertFalse(service.isActionable(DocumentExtractionService.VerificationStatus.UNVERIFIED));
    }

    @Test
    @DisplayName("only a VERIFIED status is actionable")
    void onlyVerifiedIsActionable() {
        assertTrue(service.isActionable(DocumentExtractionService.VerificationStatus.VERIFIED));
        assertFalse(service.isActionable(DocumentExtractionService.VerificationStatus.MISMATCH));
        assertFalse(service.isActionable(DocumentExtractionService.VerificationStatus.UNVERIFIED));
    }

    @Test
    @DisplayName("confirmation is requested by default")
    void confirmationIsRequested() {
        var result = service.accept("Train 12951", "ocr");

        assertNotNull(result.confirmationPrompt());
        assertTrue(properties.getDocument().isConfirmationRequired());
    }

    // ------------------------------------------------------------ masking

    @Test
    @DisplayName("a PNR in the document is masked")
    void pnrIsMasked() {
        var result = service.accept("PNR 2849102847 Train 12951", "ocr");

        // A ticket carries a PNR and a name; neither belongs in a log or a model prompt.
        assertFalse(result.maskedText().contains("2849102847"));
        assertTrue(result.maskedText().contains("2847"));
    }

    @Test
    @DisplayName("masking leaves the train number and station code intact")
    void maskingLeavesIdentifiersIntact() {
        var result = service.accept("Train 12951 from NDLS, PNR 2849102847", "ocr");

        assertTrue(result.maskedText().contains("12951"));
        assertTrue(result.maskedText().contains("NDLS"));
    }

    // ------------------------------------------------------------ verification against booking

    @Test
    @DisplayName("a field matching the booking verifies")
    void matchingFieldVerifies() {
        var status = service.verifyAgainstBooking("12951", "12951");

        assertEquals(DocumentExtractionService.VerificationStatus.VERIFIED, status);
    }

    @Test
    @DisplayName("a field contradicting the booking is a MISMATCH, not a verification")
    void contradictingFieldIsMismatch() {
        // The booking is the source of truth; a document is a copy that may be outdated or misread.
        var status = service.verifyAgainstBooking("12951", "12952");

        assertEquals(DocumentExtractionService.VerificationStatus.MISMATCH, status);
    }

    @Test
    @DisplayName("a field with nothing to verify against stays UNVERIFIED")
    void noAuthoritativeValueStaysUnverified() {
        // Unverifiable is not the same as verified.
        assertEquals(DocumentExtractionService.VerificationStatus.UNVERIFIED,
                service.verifyAgainstBooking("12951", null));
        assertEquals(DocumentExtractionService.VerificationStatus.UNVERIFIED,
                service.verifyAgainstBooking("12951", "  "));
    }

    @Test
    @DisplayName("a missing extracted value stays UNVERIFIED")
    void missingExtractedValueStaysUnverified() {
        assertEquals(DocumentExtractionService.VerificationStatus.UNVERIFIED,
                service.verifyAgainstBooking(null, "12951"));
        assertEquals(DocumentExtractionService.VerificationStatus.UNVERIFIED,
                service.verifyAgainstBooking("", "12951"));
    }

    // ------------------------------------------------------------ rejection

    @Test
    @DisplayName("an empty document is rejected")
    void emptyDocumentIsRejected() {
        var result = service.accept("   ", "ocr");

        assertFalse(result.accepted());
        assertNotNull(result.rejectionReason());
        assertFalse(result.isActionable());
    }

    @Test
    @DisplayName("a null document is rejected")
    void nullDocumentIsRejected() {
        assertFalse(service.accept(null, "ocr").accepted());
    }

    // ------------------------------------------------------------ retention

    @Test
    @DisplayName("raw documents are not retained by default")
    void rawDocumentsAreNotRetainedByDefault() {
        // A ticket image carries a PNR and a passenger's name; the extracted fields are what is
        // needed, not the image.
        assertFalse(properties.getDocument().isRetainRawDocument());
    }
}
