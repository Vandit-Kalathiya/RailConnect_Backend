package com.railconnect.insight_service.ai.intake;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies bounded voice intake.
 * <p>
 * Each bound prevents a specific failure: an unbounded upload costs real money to transcribe, and
 * processing a passenger's voice without consent is not something to do implicitly. When no provider
 * is configured the caller is told to use text, because voice is a convenience and its absence must
 * not block the underlying request.
 */
@DisplayName("Voice intake")
class VoiceIntakeServiceTest {

    private IntakeProperties properties;

    @BeforeEach
    void setUp() {
        properties = new IntakeProperties();
    }

    /** A service with no transcription provider configured. */
    private VoiceIntakeService withoutProvider() {
        @SuppressWarnings("unchecked")
        ObjectProvider<org.springframework.ai.audio.transcription.TranscriptionModel> provider =
                mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return new VoiceIntakeService(provider, properties);
    }

    private byte[] audio(int bytes) {
        return new byte[bytes];
    }

    // ------------------------------------------------------------ bounds

    @Test
    @DisplayName("an empty upload is rejected")
    void emptyUploadIsRejected() {
        var outcome = withoutProvider().transcribe(null, Duration.ofSeconds(5), true, null);

        assertEquals(VoiceIntakeService.TranscriptionOutcome.Status.REJECTED, outcome.status());
        assertEquals(VoiceIntakeService.RejectionReason.EMPTY_UPLOAD, outcome.rejectionReason());
    }

    @Test
    @DisplayName("an oversized upload is rejected before the provider is called")
    void oversizedUploadIsRejected() {
        byte[] tooBig = audio((int) properties.getAudio().getMaxBytes() + 1);

        var outcome = withoutProvider().transcribe(tooBig, Duration.ofSeconds(5), true, null);

        // Checked first: a huge upload must not reach the provider and cost anything.
        assertEquals(VoiceIntakeService.RejectionReason.TOO_LARGE, outcome.rejectionReason());
        assertNull(outcome.transcript());
    }

    @Test
    @DisplayName("an over-long clip is rejected")
    void overlongClipIsRejected() {
        var outcome = withoutProvider().transcribe(audio(1000),
                properties.getAudio().getMaxDuration().plusSeconds(1), true, null);

        assertEquals(VoiceIntakeService.RejectionReason.TOO_LONG, outcome.rejectionReason());
    }

    @Test
    @DisplayName("a clip at exactly the limits is accepted")
    void boundaryClipIsAccepted() {
        var outcome = withoutProvider().transcribe(
                audio((int) properties.getAudio().getMaxBytes()),
                properties.getAudio().getMaxDuration(), true, null);

        // Not TOO_LARGE or TOO_LONG: the boundary itself is permitted.
        assertFalse(outcome.rejectionReason() == VoiceIntakeService.RejectionReason.TOO_LARGE);
        assertFalse(outcome.rejectionReason() == VoiceIntakeService.RejectionReason.TOO_LONG);
    }

    // ------------------------------------------------------------ consent

    @Test
    @DisplayName("audio without consent is refused")
    void audioWithoutConsentIsRefused() {
        // Sending a passenger's voice to a third party is not something to do implicitly.
        var outcome = withoutProvider().transcribe(audio(1000), Duration.ofSeconds(5), false, null);

        assertEquals(VoiceIntakeService.RejectionReason.NO_CONSENT, outcome.rejectionReason());
        assertTrue(outcome.message().contains("consent"));
    }

    @Test
    @DisplayName("consent is required by default")
    void consentIsRequiredByDefault() {
        assertTrue(properties.getAudio().isConsentRequired());
    }

    @Test
    @DisplayName("consent is not required when explicitly disabled")
    void consentCanBeDisabled() {
        properties.getAudio().setConsentRequired(false);

        var outcome = withoutProvider().transcribe(audio(1000), Duration.ofSeconds(5), false, null);

        // It now reaches the provider check rather than being refused for consent.
        assertEquals(VoiceIntakeService.RejectionReason.PROVIDER_UNAVAILABLE, outcome.rejectionReason());
    }

    // ------------------------------------------------------------ text fallback

    @Test
    @DisplayName("with no provider the caller is told to use text, not given an error")
    void noProviderFallsBackToText() {
        var outcome = withoutProvider().transcribe(audio(1000), Duration.ofSeconds(5), true, null);

        // Voice is a convenience; its absence must not block the underlying request.
        assertEquals(VoiceIntakeService.TranscriptionOutcome.Status.FALLBACK_TO_TEXT, outcome.status());
        assertTrue(outcome.message().contains("type your question"));
    }

    // ------------------------------------------------------------ confidence

    @Test
    @DisplayName("a low-confidence transcript requires confirmation")
    void lowConfidenceRequiresConfirmation() {
        VoiceIntakeService service = withoutProvider();

        // A mis-heard train number produces a confident answer about the wrong train, which is worse
        // than asking the passenger to confirm.
        assertTrue(service.requiresConfirmation(0.50));
        assertTrue(service.requiresConfirmation(properties.getAudio().getMinTranscriptConfidence() - 0.01));
    }

    @Test
    @DisplayName("a confident transcript does not require confirmation")
    void highConfidenceNeedsNoConfirmation() {
        VoiceIntakeService service = withoutProvider();

        assertFalse(service.requiresConfirmation(0.95));
        assertFalse(service.requiresConfirmation(properties.getAudio().getMinTranscriptConfidence()));
    }

    // ------------------------------------------------------------ retention

    @Test
    @DisplayName("raw audio is not retained by default")
    void rawAudioIsNotRetainedByDefault() {
        // Audio of a passenger's voice is a liability with no product use: the transcript is what
        // the feature needs.
        assertFalse(properties.getAudio().isRetainRawAudio());
        assertFalse(withoutProvider().retainsRawAudio());
    }

    @Test
    @DisplayName("retention can be enabled explicitly")
    void retentionCanBeEnabled() {
        properties.getAudio().setRetainRawAudio(true);

        assertTrue(withoutProvider().retainsRawAudio());
    }

    // ------------------------------------------------------------ outcome shape

    @Test
    @DisplayName("a rejected outcome carries no transcript")
    void rejectedOutcomeCarriesNoTranscript() {
        var outcome = withoutProvider().transcribe(audio(0), Duration.ofSeconds(5), true, null);

        assertTrue(outcome.transcriptIfPresent().isEmpty());
        assertFalse(outcome.retained());
    }
}
