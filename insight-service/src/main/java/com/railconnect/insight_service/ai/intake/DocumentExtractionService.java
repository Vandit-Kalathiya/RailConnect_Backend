package com.railconnect.insight_service.ai.intake;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Document and ticket intake (T23 / Notion Feature 06).
 * <p>
 * <b>OCR is not available from the configured providers.</b> The pre-check confirmed that
 * {@code spring-ai-openai} and {@code spring-ai-google-genai} expose chat, embedding, transcription
 * and speech models, but no optical character recognition. Rather than invent an extraction
 * capability, this service accepts whatever a caller supplies as extracted text and holds it to the
 * rule that matters regardless of how it was produced:
 * <p>
 * <b>Extracted fields are {@code UNVERIFIED} and cannot be acted on until the passenger confirms
 * them and they are checked against booking-service.</b> That rule is not about OCR quality — it
 * applies to any extraction, because a mis-read train number or PNR produces a confident answer
 * about the wrong journey.
 * <p>
 * Fields are masked on the way in. A ticket image carries a PNR and a passenger name, and neither
 * belongs in a log or a model prompt.
 */
@Service
public class DocumentExtractionService {

    private final IntakeProperties properties;

    public DocumentExtractionService(IntakeProperties properties) {
        this.properties = properties;
    }

    /**
     * Accepts an extraction and marks it unverified.
     *
     * @param rawText the extracted text, from whatever produced it
     * @param source  what produced it, recorded so the provenance of a field is known
     */
    public ExtractionResult accept(String rawText, String source) {
        if (rawText == null || rawText.isBlank()) {
            return ExtractionResult.rejected("No readable text was found in that document.");
        }
        if (rawText.length() > properties.getDocument().getMaxBytes()) {
            return ExtractionResult.rejected("That document is too large to process.");
        }

        // Masked on the way in: a PNR must not be logged or placed in a prompt in full.
        String masked = LanguageEntityNormalizer.maskAllPnrs(rawText);

        return new ExtractionResult(true, masked, source != null ? source : "unknown",
                VerificationStatus.UNVERIFIED, List.of(),
                properties.getDocument().isConfirmationRequired()
                        ? "Please check these details before we use them."
                        : null,
                null);
    }

    /**
     * Whether extracted fields may be acted on.
     * <p>
     * Only {@code VERIFIED} fields may be. An {@code UNVERIFIED} field is a suggestion the passenger
     * has not yet accepted, and a {@code MISMATCH} means it contradicts the authoritative booking.
     */
    public boolean isActionable(VerificationStatus status) {
        return status == VerificationStatus.VERIFIED;
    }

    /**
     * Confirms extracted fields against the authoritative booking.
     * <p>
     * A field the passenger confirmed but which disagrees with booking-service is a
     * {@code MISMATCH}, not a verification: the booking is the source of truth, and a document is a
     * copy of it that may be outdated or misread.
     */
    public VerificationStatus verifyAgainstBooking(String extractedValue, String bookingValue) {
        if (bookingValue == null || bookingValue.isBlank()) {
            // No authoritative value to check against. Unverifiable is not the same as verified.
            return VerificationStatus.UNVERIFIED;
        }
        if (extractedValue == null || extractedValue.isBlank()) {
            return VerificationStatus.UNVERIFIED;
        }
        return extractedValue.equals(bookingValue)
                ? VerificationStatus.VERIFIED
                : VerificationStatus.MISMATCH;
    }

    /** How much an extracted field can be trusted. */
    public enum VerificationStatus {
        /** Extracted but not confirmed. Never actionable. */
        UNVERIFIED,
        /** Confirmed by the passenger and matching the authoritative booking. */
        VERIFIED,
        /** Confirmed but contradicting the authoritative booking. */
        MISMATCH
    }

    /** The result of accepting a document. */
    public record ExtractionResult(boolean accepted, String maskedText, String source,
                                   VerificationStatus status, List<Field> fields,
                                   String confirmationPrompt, String rejectionReason) {

        static ExtractionResult rejected(String reason) {
            return new ExtractionResult(false, null, null, VerificationStatus.UNVERIFIED,
                    List.of(), null, reason);
        }

        /** True when the extracted fields may be used to answer or act. */
        public boolean isActionable() {
            return accepted && status == VerificationStatus.VERIFIED;
        }
    }

    /**
     * One extracted field.
     *
     * @param name  the field, e.g. "pnr"
     * @param value the masked value
     * @param status how far it can be trusted
     */
    public record Field(String name, String value, VerificationStatus status) {
    }
}
