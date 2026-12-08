package com.railconnect.insight_service.observability;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Allowlist and redaction rules for telemetry attributes.
 * <p>
 * Telemetry leaves the application's trust boundary: metrics are scraped by Prometheus, spans are
 * exported, and logs are shipped to a central store. Anything placed in a tag, span attribute or log
 * line should be treated as published. The governing rule is therefore <b>allowlist, not denylist</b>
 * — an unknown attribute is dropped rather than trusted — because a denylist can only ever cover the
 * leaks someone thought of.
 * <p>
 * Two separate concerns are handled here:
 * <ul>
 *   <li>{@link #sanitizeTagValue} — an attribute value that is allowed to exist but might contain
 *       sensitive data (a user-supplied string, an error message).</li>
 *   <li>{@link #isAllowedTagKey} — an attribute <em>name</em>, which must be one this service has
 *       deliberately chosen to publish. This is what stops a future caller from tagging a metric
 *       with {@code pnr} or {@code userEmail}.</li>
 * </ul>
 */
public final class TelemetryRedactor {

    /** Replacement for any redacted value. Never empty, so a redaction is visible in the data. */
    public static final String REDACTED = "[redacted]";

    /**
     * Attribute names this service is allowed to publish.
     * <p>
     * Every entry is a bounded, low-cardinality dimension. Adding a name here is a deliberate
     * decision to publish it, which is exactly the review step that prevents an accidental leak.
     */
    private static final java.util.Set<String> ALLOWED_KEYS = java.util.Set.of(
            // Routing / outcome dimensions
            "topic", "outcome", "status", "reason", "channel", "triggerType", "method", "provider",
            "model", "tool", "intent", "scope", "errorType", "errorCode", "stage", "source",
            // Infrastructure dimensions
            "partition", "consumerGroup", "instance", "operation", "direction", "result",
            // AI-specific, all bounded vocabularies
            "promptVersion", "schemaVersion", "freshness", "citationStatus", "suppressionReason",
            "predictionMethod", "featureEnabled");

    /** Attribute names that must never be published, even if someone adds them to the allowlist. */
    private static final java.util.Set<String> FORBIDDEN_KEYS = java.util.Set.of(
            "pnr", "userid", "user_id", "email", "phone", "phonenumber", "phone_number",
            "password", "token", "accesstoken", "access_token", "refreshtoken", "refresh_token",
            "secret", "apikey", "api_key", "authorization", "cookie", "session", "sessionid",
            "session_id", "prompt", "systemprompt", "system_prompt", "usermessage", "user_message",
            "message", "content", "payload", "chainofthought", "chain_of_thought", "reasoning",
            "mfa", "mfasecret", "mfa_secret", "backupcode", "backup_code", "cardnumber", "cvv");

    // ---------------------------------------------------------------- value patterns

    /** A 10-digit PNR. Digit-boundary anchored so a longer number is not partially masked. */
    private static final Pattern PNR = Pattern.compile("(?<!\\d)\\d{10}(?!\\d)");

    /** An email address. */
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /** An Indian mobile number, with or without +91 and separators. */
    private static final Pattern PHONE = Pattern.compile(
            "(?:\\+?91[\\s-]?)?[6-9]\\d{4}[\\s-]?\\d{5}");

    /** A JWT or long opaque bearer token. */
    private static final Pattern TOKEN = Pattern.compile(
            "eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{5,}");

    /** Key/value shapes such as {@code api_key=abc} or {@code "password": "x"}. */
    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?i)(password|passwd|secret|api[_-]?key|token|authorization)\\s*[:=]\\s*\\S+");

    private TelemetryRedactor() {
    }

    /**
     * @return true when this attribute name may be published.
     *         Forbidden names always lose, even if present in the allowlist, so the two sets cannot
     *         contradict each other by mistake.
     */
    public static boolean isAllowedTagKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        if (FORBIDDEN_KEYS.contains(normalized)) {
            return false;
        }
        return ALLOWED_KEYS.contains(key.trim());
    }

    /**
     * Redacts sensitive patterns from an allowed attribute's value.
     *
     * @return the value with any PNR, email, phone, token or secret assignment replaced, or
     *         {@link #REDACTED} when the whole value is sensitive.
     */
    public static String sanitizeTagValue(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String sanitized = value;
        sanitized = TOKEN.matcher(sanitized).replaceAll(REDACTED);
        sanitized = EMAIL.matcher(sanitized).replaceAll(REDACTED);
        sanitized = PHONE.matcher(sanitized).replaceAll(REDACTED);
        sanitized = PNR.matcher(sanitized).replaceAll(REDACTED);
        sanitized = SECRET_ASSIGNMENT.matcher(sanitized).replaceAll("$1=" + REDACTED);
        return sanitized;
    }

    /**
     * Redacts sensitive patterns from a log message or span attribute.
     * <p>
     * Same rules as {@link #sanitizeTagValue}; named separately because the intent differs and a
     * future change (for example allowing correlation ids in logs but not in metric tags) should be
     * able to diverge here.
     */
    public static String sanitizeText(String text) {
        return sanitizeTagValue(text);
    }

    /** @return true when the text contains something that would be redacted. */
    public static boolean containsSensitiveData(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        return TOKEN.matcher(text).find()
                || EMAIL.matcher(text).find()
                || PHONE.matcher(text).find()
                || PNR.matcher(text).find()
                || SECRET_ASSIGNMENT.matcher(text).find();
    }
}
