package com.railconnect.insight_service.ai;

/**
 * Raised when no configured AI provider (OpenAI/Gemini) could satisfy a request,
 * either because both are disabled/unconfigured or because both failed at runtime.
 * Callers are expected to degrade gracefully (e.g. a clearly-labelled rule-based
 * estimate) rather than fabricate AI-looking output.
 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
