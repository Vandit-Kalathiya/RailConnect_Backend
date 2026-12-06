package com.railconnect.insight_service.ai;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins which AI provider failures are worth retrying against the fallback provider.
 * <p>
 * The regression this guards against: every exception was previously treated as an outage, so a
 * deterministic request error (bad key, malformed prompt, unsupported option) was retried against
 * the second provider, doubling latency and cost and reporting a misleading "both providers
 * failed" message instead of the real cause.
 */
class AiFailureClassifierTest {

    // ------------------------------------------------------------ retryable (transient)

    @Test
    void timeoutsAreRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(new SocketTimeoutException("read timed out")));
        assertTrue(AiFailureClassifier.isRetryable(new HttpTimeoutException("request timed out")));
        assertTrue(AiFailureClassifier.isRetryable(new TimeoutException("timed out")));
    }

    @Test
    void connectionFailuresAreRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(new IOException("connection reset")));
        assertTrue(AiFailureClassifier.isRetryable(new ResourceAccessException("connect refused")));
    }

    @Test
    void serverErrorsAreRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(
                HttpServerErrorException.create(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "500", null, null, null)));
        assertTrue(AiFailureClassifier.isRetryable(
                HttpServerErrorException.create(org.springframework.http.HttpStatus.BAD_GATEWAY,
                        "502", null, null, null)));
        assertTrue(AiFailureClassifier.isRetryable(
                HttpServerErrorException.create(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                        "503", null, null, null)));
    }

    @Test
    void rateLimitingIsRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                        "429", null, null, null)));
    }

    @Test
    void requestTimeoutStatusIsRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.REQUEST_TIMEOUT,
                        "408", null, null, null)));
    }

    @Test
    void wrappedTransportErrorsAreRetryable() {
        RuntimeException wrapped = new RuntimeException("provider call failed",
                new IOException("connection reset by peer"));
        assertTrue(AiFailureClassifier.isRetryable(wrapped),
                "a transport error nested in a provider wrapper must still be recognised");
    }

    @Test
    void webClientRateLimitIsRetryable() {
        assertTrue(AiFailureClassifier.isRetryable(
                WebClientResponseException.create(429, "Too Many Requests", null, null, null)));
    }

    // ------------------------------------------------------------ non-retryable (deterministic)

    @Test
    void authenticationFailuresAreNotRetryable() {
        assertFalse(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.UNAUTHORIZED,
                        "401", null, null, null)),
                "an invalid key will fail identically on the other provider");
        assertFalse(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.FORBIDDEN,
                        "403", null, null, null)));
    }

    @Test
    void malformedRequestFailuresAreNotRetryable() {
        assertFalse(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.BAD_REQUEST,
                        "400", null, null, null)),
                "a rejected request must surface, not be retried elsewhere");
    }

    @Test
    void notFoundAndUnprocessableAreNotRetryable() {
        assertFalse(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.NOT_FOUND,
                        "404", null, null, null)));
        assertFalse(AiFailureClassifier.isRetryable(
                HttpClientErrorException.create(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                        "422", null, null, null)));
    }

    @Test
    void validationAndConfigurationErrorsAreNotRetryable() {
        assertFalse(AiFailureClassifier.isRetryable(new IllegalArgumentException("unknown model option")));
        assertFalse(AiFailureClassifier.isRetryable(new IllegalStateException("provider not configured")));
        assertFalse(AiFailureClassifier.isRetryable(new NullPointerException("missing prompt")));
    }

    @Test
    void unknownFailuresAreNotRetryableByDefault() {
        assertFalse(AiFailureClassifier.isRetryable(new RuntimeException("something unexpected")),
                "unknown failures must fail fast rather than be masked as an outage");
        assertFalse(AiFailureClassifier.isRetryable(null));
    }

    // ------------------------------------------------------------ provider-specific messages

    @Test
    void geminiStyleStatusMessagesAreClassified() {
        assertFalse(AiFailureClassifier.isRetryable(
                        new RuntimeException("UNAUTHENTICATED: API key not valid")),
                "an auth problem must not fail over");
        assertTrue(AiFailureClassifier.isRetryable(
                        new RuntimeException("RESOURCE_EXHAUSTED: quota exceeded")),
                "quota exhaustion is transient");
        assertTrue(AiFailureClassifier.isRetryable(
                        new RuntimeException("UNAVAILABLE: model overloaded")),
                "an overloaded model is transient");
    }

    @Test
    void numericStatusInMessageIsClassified() {
        assertTrue(AiFailureClassifier.isRetryable(new RuntimeException("upstream returned 503 Service Unavailable")));
        assertFalse(AiFailureClassifier.isRetryable(new RuntimeException("upstream returned 400 Bad Request")));
    }

    @Test
    void selfReferencingCauseDoesNotLoop() {
        RuntimeException selfRef = new RuntimeException("cyclic") {
            @Override
            public synchronized Throwable getCause() {
                return this;
            }
        };
        assertFalse(AiFailureClassifier.isRetryable(selfRef),
                "a self-referencing cause chain must terminate rather than loop");
    }
}
