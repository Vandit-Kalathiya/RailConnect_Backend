package com.railconnect.insight_service.observability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the telemetry allowlist and redaction rules.
 * <p>
 * Telemetry leaves the trust boundary — metrics are scraped, spans exported, logs shipped — so
 * anything placed in a tag or span attribute should be treated as published. These tests assert that
 * PNRs, emails, phone numbers, tokens and prompts cannot reach it.
 */
class TelemetryRedactorTest {

    // ------------------------------------------------------------ key allowlist

    @Test
    void boundedDimensionKeysAreAllowed() {
        assertTrue(TelemetryRedactor.isAllowedTagKey("topic"));
        assertTrue(TelemetryRedactor.isAllowedTagKey("outcome"));
        assertTrue(TelemetryRedactor.isAllowedTagKey("provider"));
        assertTrue(TelemetryRedactor.isAllowedTagKey("tool"));
        assertTrue(TelemetryRedactor.isAllowedTagKey("suppressionReason"));
    }

    @Test
    void identityAndPayloadKeysAreRejected() {
        // The regression this guards against: a future caller tagging a metric with a PNR or user id
        // and publishing passenger data to Prometheus.
        assertFalse(TelemetryRedactor.isAllowedTagKey("pnr"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("userId"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("user_id"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("email"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("phoneNumber"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("password"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("token"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("apiKey"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("prompt"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("chainOfThought"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("mfaSecret"));
    }

    @Test
    void unknownKeysAreRejectedByDefault() {
        // Allowlist, not denylist: an unrecognised dimension is dropped rather than trusted.
        assertFalse(TelemetryRedactor.isAllowedTagKey("someNewDimension"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("passengerName"));
        assertFalse(TelemetryRedactor.isAllowedTagKey(null));
        assertFalse(TelemetryRedactor.isAllowedTagKey(""));
        assertFalse(TelemetryRedactor.isAllowedTagKey("   "));
    }

    @Test
    void keyMatchingIsCaseInsensitiveForTheForbiddenSet() {
        // A caller must not be able to bypass the blocklist by varying capitalisation.
        assertFalse(TelemetryRedactor.isAllowedTagKey("PNR"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("Pnr"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("USERID"));
        assertFalse(TelemetryRedactor.isAllowedTagKey("AccessToken"));
    }

    // ------------------------------------------------------------ value redaction

    @Test
    void aPnrInsideAnAllowedValueIsRedacted() {
        String sanitized = TelemetryRedactor.sanitizeTagValue("lookup failed for 2849102847");
        assertFalse(sanitized.contains("2849102847"), "a PNR must never appear in telemetry");
        assertTrue(sanitized.contains(TelemetryRedactor.REDACTED));
    }

    @Test
    void anEmailIsRedacted() {
        String sanitized = TelemetryRedactor.sanitizeTagValue("notify alice.smith@railconnect.com failed");
        assertFalse(sanitized.contains("alice.smith@railconnect.com"));
        assertTrue(sanitized.contains(TelemetryRedactor.REDACTED));
    }

    @Test
    void aPhoneNumberIsRedacted() {
        for (String phone : new String[]{"+919876543210", "9876543210", "+91 98765 43210"}) {
            String sanitized = TelemetryRedactor.sanitizeTagValue("sms to " + phone + " bounced");
            assertFalse(sanitized.contains(phone), "phone number leaked: " + phone);
        }
    }

    @Test
    void aJwtIsRedacted() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyLTEifQ.abc123def456";
        String sanitized = TelemetryRedactor.sanitizeTagValue("auth header " + jwt);
        assertFalse(sanitized.contains(jwt), "a token must never appear in telemetry");
    }

    @Test
    void aSecretAssignmentIsRedacted() {
        String sanitized = TelemetryRedactor.sanitizeTagValue("api_key=sk-live-abcdef123456");
        assertFalse(sanitized.contains("sk-live-abcdef123456"));

        String password = TelemetryRedactor.sanitizeTagValue("password: hunter2");
        assertFalse(password.contains("hunter2"));
    }

    @Test
    void ordinaryOperationalValuesSurviveUnchanged() {
        // Redaction must not destroy the signal it exists to protect.
        assertEquals("insight.events", TelemetryRedactor.sanitizeTagValue("insight.events"));
        assertEquals("GEMINI", TelemetryRedactor.sanitizeTagValue("GEMINI"));
        assertEquals("DELAY_IMPACT", TelemetryRedactor.sanitizeTagValue("DELAY_IMPACT"));
        assertEquals("RATE_LIMITED", TelemetryRedactor.sanitizeTagValue("RATE_LIMITED"));
        assertEquals("PENDING", TelemetryRedactor.sanitizeTagValue("PENDING"));
    }

    @Test
    void aTenDigitNumberThatIsNotAPnrIsStillRedactedConservatively() {
        // A bare 10-digit run is indistinguishable from a PNR, so it is masked. Being conservative
        // costs one dimension; guessing wrong publishes a passenger's booking reference.
        assertFalse(TelemetryRedactor.sanitizeTagValue("ref 1234567890").contains("1234567890"));
    }

    @Test
    void shortNumbersAreNotMistakenForPnrs() {
        // Batch sizes, counts and durations are common legitimate numeric tag values.
        assertEquals("2000", TelemetryRedactor.sanitizeTagValue("2000"));
        assertEquals("429", TelemetryRedactor.sanitizeTagValue("429"));
        assertEquals("50", TelemetryRedactor.sanitizeTagValue("50"));
    }

    // ------------------------------------------------------------ detection helper

    @Test
    void sensitiveDataIsDetected() {
        assertTrue(TelemetryRedactor.containsSensitiveData("pnr 2849102847"));
        assertTrue(TelemetryRedactor.containsSensitiveData("alice@example.com"));
        assertTrue(TelemetryRedactor.containsSensitiveData("+919876543210"));
        assertTrue(TelemetryRedactor.containsSensitiveData("api_key=abc123"));
    }

    @Test
    void ordinaryTextIsNotFlagged() {
        assertFalse(TelemetryRedactor.containsSensitiveData("topic=booking.events outcome=processed"));
        assertFalse(TelemetryRedactor.containsSensitiveData("provider GEMINI returned 429"));
        assertFalse(TelemetryRedactor.containsSensitiveData(null));
        assertFalse(TelemetryRedactor.containsSensitiveData(""));
    }

    @Test
    void multipleSensitiveValuesInOneStringAreAllRedacted() {
        String sanitized = TelemetryRedactor.sanitizeTagValue(
                "pnr 2849102847 for alice@railconnect.com on +919876543210");
        assertFalse(sanitized.contains("2849102847"));
        assertFalse(sanitized.contains("alice@railconnect.com"));
        assertFalse(sanitized.contains("+919876543210"));
    }
}
