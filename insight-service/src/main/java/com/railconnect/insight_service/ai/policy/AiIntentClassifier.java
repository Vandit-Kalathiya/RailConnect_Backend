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
            "\\b(pnr|pnrs|booking number|booking status|ticket status|my bookings?|my tickets?|"
                    + "my trips?|reservations?|cancel my|cancel ticket|cancel booking|"
                    + "refund status|fare paid|booked|upcoming trips?|upcoming journeys?|"
                    + "past bookings?|\\d{10})\\b");

    private static final Pattern TRAIN_STATUS = Pattern.compile(
            "\\b(delay|delays|delayed|late|running status|live status|on time|on-time|where is|"
                    + "arrival|arrives?|arriving|departure|departs?|departing|punctuality|"
                    + "rescheduled|diverted|cancelled train)\\b");

    private static final Pattern STATION_INFO = Pattern.compile(
            "\\b(stations?|platforms?|amenit(y|ies)|facilit(y|ies)|zone|code for|station code|"
                    + "which station|waiting room|retiring room|cloak room)\\b");

    private static final Pattern TRAIN_SEARCH = Pattern.compile(
            "\\b(trains?|schedules?|timings?|available|availability|seats?|berths?|coach(es)?|"
                    + "from .+ to(\\s|$)|[a-z]{2,5}\\s+to\\s+[a-z]{2,5}|between .+ and .+\\b|"
                    + "routes?|how do i get|which train|book a train|find trains?|search trains?|"
                    + "next train|rajdhani|shatabdi|vande bharat|duronto|garib rath|superfast|"
                    + "express|sleeper|fares?|1a|2a|3a|3e|sl|cc|ec|2s)\\b");

    private static final Pattern RAILWAY_POLICY = Pattern.compile(
            "\\b(polic(y|ies)|rules?|baggage|luggage|allowed|regulations?|guidelines?|faqs?|"
                    + "senior citizens?|concessions?|terms|cancellation|refunds?(?!\\s+status)|tatkal|rac|"
                    + "waitlist|waiting list|wl(\\s*\\d+)?|confirm(ation)?(\\s+(chances?|probability))?|"
                    + "wheelchair|accessibility|id proof|child fare|"
                    + "chart preparation|boarding|e-ticket|tdr)\\b");

    private static final Pattern GREETING_OR_HELP = Pattern.compile(
            "^(hi|hello|hey|hii+|good (morning|afternoon|evening)|greetings|help|"
                    + "what can you do|who are you|how can you help).*$");

    private static final Pattern FOLLOW_UP_HINT = Pattern.compile(
            "\\b(\\d{4}-\\d{2}-\\d{2}|\\d{4,5}|today|tomorrow|day after|next (week|monday|tuesday|"
                    + "wednesday|thursday|friday|saturday|sunday)|yes|yeah|yep|no|ok|okay|sure|"
                    + "please|thanks|thank you|more|next|other|another|1a|2a|3a|3e|sl|cc|ec|2s|fc|"
                    + "sleeper|ac|first|second|third|what about|how about|show me|check that|"
                    + "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\b");

    private static final Pattern CLEARLY_OFF_TOPIC = Pattern.compile(
            "\\b(weather|poem|poetry|joke|jokes|recipe|movie|movies|cricket|football|stock|stocks|"
                    + "bitcoin|crypto|horoscope|astrology|programming|python|java)\\b");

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

    /** @return true when the message is a greeting or general capability/help question. */
    public boolean isGreetingOrHelp(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String text = message.trim().toLowerCase(Locale.ROOT);
        return GREETING_OR_HELP.matcher(text).matches();
    }

    /**
     * @return true when a short message in an active railway conversation looks like a
     *         conversational follow-up (date, class, confirmation, train number) rather than an
     *         unrelated topic.
     */
    public boolean isLikelyFollowUp(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String text = message.trim().toLowerCase(Locale.ROOT);
        if (CLEARLY_OFF_TOPIC.matcher(text).find()) {
            return false;
        }
        if (FOLLOW_UP_HINT.matcher(text).find()) {
            return true;
        }
        // Short 2-5 letter station code reply (e.g. "NDLS", "MMCT")
        return message.trim().matches("^[A-Za-z]{2,5}$");
    }
}
