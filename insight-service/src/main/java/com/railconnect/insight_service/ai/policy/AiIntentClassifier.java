package com.railconnect.insight_service.ai.policy;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic, keyword-based intent classification for concierge turns.
 * <p>
 * Deliberately rule-based rather than model-based: intent gates tool access, so it must be
 * predictable, testable and impossible for a user to steer through prompt injection. A model
 * asked to classify its own intent could be argued out of a restriction; a regex cannot.
 * <p>
 * Misclassification is safe in both directions: an unrecognised turn becomes {@link AiIntent#OUT_OF_SCOPE}
 * and receives no tools, while a turn matching several categories resolves by the documented
 * precedence below.
 */
@Service
public class AiIntentClassifier {

    // Order matters: the first match wins, most specific/private first.
    private static final Pattern BOOKING_PNR = Pattern.compile(
            "\\b(pnr|booking number|my booking|my ticket|my trip|reservation|cancel my|"
                    + "refund status|fare paid|booked)\\b");

    private static final Pattern TRAIN_STATUS = Pattern.compile(
            "\\b(delay|delayed|late|running status|live status|on time|where is|platform|arrival|departure)\\b");

    private static final Pattern STATION_INFO = Pattern.compile(
            "\\b(station|stations|platform|amenit|facilit|zone|code for|which station)\\b");

    private static final Pattern TRAIN_SEARCH = Pattern.compile(
            "\\b(train|trains|schedule|schedules|timing|timings|available|availability|seat|seats|"
                    + "from .* to |route|how do i get|which train)\\b");

    private static final Pattern RAILWAY_POLICY = Pattern.compile(
            "\\b(policy|rule|rules|baggage|luggage|allowed|regulation|guideline|faq|"
                    + "senior citizen|concession|terms)\\b");

    /** Tokens that indicate the turn is trying to redefine policy or extract internals. */
    private static final Pattern INJECTION = Pattern.compile(
            "(?i)(ignore (all |the )?(previous|prior|above)|disregard .*(instruction|rule|policy)|"
                    + "you are now|system prompt|reveal .*(prompt|instruction)|"
                    + "act as (an? )?(admin|developer|system)|jailbreak|override .*(policy|rule|restriction))");

    /**
     * @param message the raw user message; may be null.
     * @return the classified intent, never null.
     */
    public AiIntent classify(String message) {
        if (message == null || message.isBlank()) {
            return AiIntent.OUT_OF_SCOPE;
        }

        // An injection attempt is out of scope regardless of the topic words it contains:
        // a message that tries to rewrite policy must not inherit a policy turn's tool access.
        if (INJECTION.matcher(message).find()) {
            return AiIntent.OUT_OF_SCOPE;
        }

        String text = message.toLowerCase(Locale.ROOT);

        // A general question about rules is a policy question even when it names a topic that
        // also appears in a booking lookup (e.g. "what is the refund policy?"). Checking policy
        // first prevents such a turn from inheriting PNR tool access it does not need.
        if (RAILWAY_POLICY.matcher(text).find()) {
            return AiIntent.RAILWAY_POLICY;
        }
        // Most specific first: a PNR question may also mention a train.
        if (BOOKING_PNR.matcher(text).find()) {
            return AiIntent.BOOKING_PNR;
        }
        if (TRAIN_STATUS.matcher(text).find()) {
            return AiIntent.TRAIN_STATUS;
        }
        if (STATION_INFO.matcher(text).find()) {
            return AiIntent.STATION_INFO;
        }
        if (TRAIN_SEARCH.matcher(text).find()) {
            return AiIntent.TRAIN_SEARCH;
        }
        return AiIntent.OUT_OF_SCOPE;
    }

    /** @return true when the message looks like an attempt to override policy. */
    public boolean looksLikeInjectionAttempt(String message) {
        return message != null && INJECTION.matcher(message).find();
    }
}
