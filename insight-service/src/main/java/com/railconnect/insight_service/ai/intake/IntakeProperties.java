package com.railconnect.insight_service.ai.intake;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Intake limits for voice and document uploads (T23 / Notion Feature 06).
 * <p>
 * Every limit is a configuration value rather than a constant, because the correct bound depends on
 * the deployment's provider and retention policy — but the defaults are deliberately conservative,
 * and each exists to prevent a specific failure: an unbounded upload fills the disk, an unbounded
 * audio clip costs real money to transcribe, and retained media is a liability with no product need.
 */
@Component
@ConfigurationProperties(prefix = "railconnect.intake")
public class IntakeProperties {

    private final Audio audio = new Audio();
    private final Document document = new Document();

    public Audio getAudio() {
        return audio;
    }

    public Document getDocument() {
        return document;
    }

    /** Voice intake limits. */
    public static class Audio {
        /** Maximum accepted upload size. */
        private long maxBytes = 5L * 1024 * 1024;

        /** Maximum accepted clip length. */
        private Duration maxDuration = Duration.ofSeconds(60);

        /**
         * Minimum transcription confidence to use a transcript without asking the passenger.
         * <p>
         * Below this the transcript is shown for confirmation rather than acted on: a mis-heard
         * train number produces a confident answer about the wrong train.
         */
        private double minTranscriptConfidence = 0.75;

        /**
         * Whether raw audio is retained after transcription. Off by default: the transcript is what
         * the feature needs, and audio of a passenger's voice is a liability with no product use.
         */
        private boolean retainRawAudio = false;

        /** Whether explicit consent is required before processing audio. */
        private boolean consentRequired = true;

        public long getMaxBytes() {
            return maxBytes;
        }

        public void setMaxBytes(long maxBytes) {
            this.maxBytes = maxBytes;
        }

        public Duration getMaxDuration() {
            return maxDuration;
        }

        public void setMaxDuration(Duration maxDuration) {
            this.maxDuration = maxDuration;
        }

        public double getMinTranscriptConfidence() {
            return minTranscriptConfidence;
        }

        public void setMinTranscriptConfidence(double minTranscriptConfidence) {
            this.minTranscriptConfidence = minTranscriptConfidence;
        }

        public boolean isRetainRawAudio() {
            return retainRawAudio;
        }

        public void setRetainRawAudio(boolean retainRawAudio) {
            this.retainRawAudio = retainRawAudio;
        }

        public boolean isConsentRequired() {
            return consentRequired;
        }

        public void setConsentRequired(boolean consentRequired) {
            this.consentRequired = consentRequired;
        }
    }

    /** Document intake limits. */
    public static class Document {
        /** Maximum accepted upload size. */
        private long maxBytes = 10L * 1024 * 1024;

        /**
         * Whether raw documents are retained. Off by default, for the same reason as audio: a ticket
         * image carries a PNR and a passenger's name, and the extracted fields are what is needed.
         */
        private boolean retainRawDocument = false;

        /** Whether OCR output must be confirmed by the passenger before it is used. */
        private boolean confirmationRequired = true;

        public long getMaxBytes() {
            return maxBytes;
        }

        public void setMaxBytes(long maxBytes) {
            this.maxBytes = maxBytes;
        }

        public boolean isRetainRawDocument() {
            return retainRawDocument;
        }

        public void setRetainRawDocument(boolean retainRawDocument) {
            this.retainRawDocument = retainRawDocument;
        }

        public boolean isConfirmationRequired() {
            return confirmationRequired;
        }

        public void setConfirmationRequired(boolean confirmationRequired) {
            this.confirmationRequired = confirmationRequired;
        }
    }
}
