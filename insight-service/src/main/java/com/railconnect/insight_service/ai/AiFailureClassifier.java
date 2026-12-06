package com.railconnect.insight_service.ai;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;

/**
 * Decides whether an AI provider failure is worth retrying against a fallback provider.
 * <p>
 * This distinction matters because the two providers share the same request, model contract and
 * configuration surface. A malformed prompt, an invalid API key or an unsupported option will
 * fail identically on both, so retrying it doubles latency and cost while hiding the real cause
 * behind a generic "both providers failed" error. Only failures that another provider could
 * plausibly survive — timeouts, rate limits, connection errors and 5xx — are retryable.
 * <p>
 * Unknown failures are treated as <b>not</b> retryable: failing fast and surfacing the real error
 * is preferable to masking a deterministic defect as an outage.
 */
public final class AiFailureClassifier {

    private AiFailureClassifier() {
    }

    /**
     * @return true when the failure is transient and another provider may succeed.
     */
    public static boolean isRetryable(Throwable failure) {
        if (failure == null) {
            return false;
        }

        // Walk the cause chain: provider SDKs commonly wrap the transport error.
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current == failure && isRetryableDirectly(current)) {
                return true;
            }
            if (current != failure && isRetryableDirectly(current)) {
                return true;
            }
            if (current.getCause() == current) {
                break; // defensive: self-referencing cause
            }
        }
        return false;
    }

    private static boolean isRetryableDirectly(Throwable t) {
        // Explicit transport/timeout failures.
        if (t instanceof SocketTimeoutException
                || t instanceof HttpTimeoutException
                || t instanceof TimeoutException
                || t instanceof ResourceAccessException
                || t instanceof IOException) {
            return true;
        }

        // Rate limiting and server-side faults are worth another provider.
        if (t instanceof HttpServerErrorException) {
            return true;
        }
        if (t instanceof WebClientResponseException wcre) {
            return isRetryableStatus(wcre.getStatusCode().value());
        }
        if (t instanceof HttpClientErrorException hcee) {
            return isRetryableStatus(hcee.getStatusCode().value());
        }

        return isRetryableStatus(extractStatusCode(t));
    }

    /**
     * 408 (request timeout) and 429 (rate limited) are transient even though they are 4xx.
     * Other 4xx values indicate a request the caller must fix, not one to retry elsewhere.
     */
    private static boolean isRetryableStatus(int status) {
        if (status <= 0) {
            return false;
        }
        if (status == 408 || status == 429) {
            return true;
        }
        if (status >= 500 && status <= 599) {
            return true;
        }
        return false;
    }

    /**
     * Best-effort status extraction for provider-specific exceptions that expose a code
     * without extending a known Spring HTTP exception type. Provider SDKs frequently surface
     * the gRPC status name in the message rather than as a numeric code.
     */
    private static int extractStatusCode(Throwable t) {
        String message = t.getMessage() == null ? "" : t.getMessage().toLowerCase();

        // Google GenAI and similar SDKs surface the status name in the message/type.
        if (message.contains("unauthenticated") || message.contains("permission_denied")
                || message.contains("invalid_argument") || message.contains("not_found")
                || message.contains("failed_precondition")) {
            return 400;
        }
        if (message.contains("resource_exhausted")) {
            return 429;
        }
        if (message.contains("unavailable") || message.contains("internal")
                || message.contains("deadline_exceeded") || message.contains("aborted")) {
            return 503;
        }

        // Explicit numeric status in the message, e.g. "429 Too Many Requests".
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\b(4\\d\\d|5\\d\\d)\\b")
                .matcher(message);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }
}
