package com.railconnect.insight_service.ai;

import com.railconnect.common.exception.BaseException;

/**
 * Raised when no configured AI provider (OpenAI/Gemini) could satisfy a request,
 * either because both are disabled/unconfigured or because both failed at runtime.
 * Callers are expected to degrade gracefully (e.g. a clearly-labelled rule-based
 * estimate) rather than fabricate AI-looking output.
 */
public class AiUnavailableException extends BaseException {

    public AiUnavailableException(String message) {
        super("AI_UNAVAILABLE", message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super("AI_UNAVAILABLE", message, cause);
    }
}
