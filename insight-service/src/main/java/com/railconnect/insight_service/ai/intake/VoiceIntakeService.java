package com.railconnect.insight_service.ai.intake;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.ai.audio.transcription.TranscriptionModel;

import java.time.Duration;
import java.util.Optional;

/**
 * Voice intake: bounded audio in, a transcript (or a clear refusal) out (T23 / Notion Feature 06).
 * <p>
 * Three rules, each preventing a specific failure:
 * <ul>
 *   <li><b>Bounds are checked before the provider is called.</b> A 40 MB upload or a ten-minute clip
 *       is rejected before it costs anything to transcribe.</li>
 *   <li><b>Consent is required before processing.</b> Sending a passenger's voice to a third-party
 *       provider is not something to do implicitly.</li>
 *   <li><b>Low confidence is surfaced, not acted on.</b> A mis-heard train number produces a
 *       confident answer about the wrong train, so the transcript is returned for confirmation
 *       instead.</li>
 * </ul>
 * When no provider is configured, the caller is told to fall back to text rather than being given an
 * error — voice is a convenience, and its absence must not block the underlying request.
 */
@Service
public class VoiceIntakeService {

    private static final Logger log = LoggerFactory.getLogger(VoiceIntakeService.class);

    private final ObjectProvider<TranscriptionModel> transcriptionModelProvider;
    private final IntakeProperties properties;

    public VoiceIntakeService(ObjectProvider<TranscriptionModel> transcriptionModelProvider,
                              IntakeProperties properties) {
        this.transcriptionModelProvider = transcriptionModelProvider;
        this.properties = properties;
    }

    /**
     * Transcribes an audio upload.
     *
     * @param audioBytes     the upload
     * @param duration       the clip length, as reported by the client
     * @param consentGranted whether the passenger consented to voice processing
     * @param languageHint   an optional BCP-47 language hint
     */
    public TranscriptionOutcome transcribe(byte[] audioBytes, Duration duration, boolean consentGranted,
                                           String languageHint) {

        IntakeProperties.Audio limits = properties.getAudio();

        if (audioBytes == null || audioBytes.length == 0) {
            return TranscriptionOutcome.rejected(RejectionReason.EMPTY_UPLOAD,
                    "No audio was received. Please record again or type your question.");
        }

        // Checked before anything else: a huge upload must not reach the provider.
        if (audioBytes.length > limits.getMaxBytes()) {
            return TranscriptionOutcome.rejected(RejectionReason.TOO_LARGE,
                    "That recording is too large. Please keep it under %d MB, or type your question."
                            .formatted(limits.getMaxBytes() / (1024 * 1024)));
        }
        if (duration != null && duration.compareTo(limits.getMaxDuration()) > 0) {
            return TranscriptionOutcome.rejected(RejectionReason.TOO_LONG,
                    "That recording is too long. Please keep it under %d seconds, or type your question."
                            .formatted(limits.getMaxDuration().toSeconds()));
        }
        if (limits.isConsentRequired() && !consentGranted) {
            // Sending a passenger's voice to a third party is not something to do implicitly.
            return TranscriptionOutcome.rejected(RejectionReason.NO_CONSENT,
                    "Voice input needs your consent before it can be processed. You can also type your question.");
        }

        TranscriptionModel model = transcriptionModelProvider.getIfAvailable();
        if (model == null) {
            // Not an error: voice is a convenience, and its absence must not block the request.
            return TranscriptionOutcome.fallbackToText(
                    "Voice input is unavailable right now. Please type your question.");
        }

        try {
            String transcript = callProvider(model, audioBytes, languageHint);
            if (transcript == null || transcript.isBlank()) {
                return TranscriptionOutcome.fallbackToText(
                        "We could not make out that recording. Please try again or type your question.");
            }
            // The provider returns text; whether it is confident enough to act on is decided by the
            // caller against its own confidence signal, which this method does not invent.
            return TranscriptionOutcome.transcribed(transcript, limits.isRetainRawAudio());
        } catch (Exception ex) {
            log.warn("Transcription failed: {}", ex.getMessage());
            return TranscriptionOutcome.fallbackToText(
                    "We could not process that recording. Please try again or type your question.");
        }
    }

    /** Calls the provider. Separated so a test can substitute it without a real provider. */
    protected String callProvider(TranscriptionModel model, byte[] audioBytes, String languageHint) {
        var resource = new org.springframework.core.io.ByteArrayResource(audioBytes);
        // The single-argument constructor is used deliberately: passing no options means the
        // provider's own defaults apply, rather than this service asserting transcription settings
        // it cannot verify against the configured provider.
        var response = model.call(
                new org.springframework.ai.audio.transcription.AudioTranscriptionPrompt(resource));
        return response != null && response.getResult() != null
                ? response.getResult().getOutput()
                : null;
    }

    /**
     * Whether a transcript is confident enough to act on without confirmation.
     * <p>
     * Below the threshold the passenger must confirm: a mis-heard train number produces a confident
     * answer about the wrong train, which is worse than asking.
     */
    public boolean requiresConfirmation(double confidence) {
        return confidence < properties.getAudio().getMinTranscriptConfidence();
    }

    /** Whether raw audio is retained after transcription. */
    public boolean retainsRawAudio() {
        return properties.getAudio().isRetainRawAudio();
    }

    /** Why audio was not transcribed. */
    public enum RejectionReason {
        EMPTY_UPLOAD,
        TOO_LARGE,
        TOO_LONG,
        NO_CONSENT,
        /** No provider is configured; the caller should ask for text. */
        PROVIDER_UNAVAILABLE
    }

    /**
     * The outcome of a transcription attempt.
     *
     * @param status         what happened
     * @param transcript     the transcript, when one was produced
     * @param message        a user-facing explanation, when something needs saying
     * @param retained       whether the raw audio was kept
     */
    public record TranscriptionOutcome(Status status, String transcript, String message,
                                       RejectionReason rejectionReason, boolean retained) {

        /** How a transcription attempt ended. */
        public enum Status {
            /** A transcript was produced. */
            TRANSCRIBED,
            /** The audio was refused. */
            REJECTED,
            /** Voice is unavailable; the caller should ask for text. */
            FALLBACK_TO_TEXT
        }

        static TranscriptionOutcome transcribed(String transcript, boolean retained) {
            return new TranscriptionOutcome(Status.TRANSCRIBED, transcript, null, null, retained);
        }

        static TranscriptionOutcome rejected(RejectionReason reason, String message) {
            return new TranscriptionOutcome(Status.REJECTED, null, message, reason, false);
        }

        static TranscriptionOutcome fallbackToText(String message) {
            return new TranscriptionOutcome(Status.FALLBACK_TO_TEXT, null, message,
                    RejectionReason.PROVIDER_UNAVAILABLE, false);
        }

        /** The transcript, when there is one. */
        public Optional<String> transcriptIfPresent() {
            return Optional.ofNullable(transcript);
        }
    }
}
