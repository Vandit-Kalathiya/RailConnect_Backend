package com.railconnect.insight_service.ai.tools;

import org.springframework.stereotype.Component;

/**
 * Holds the authenticated subject for the duration of a single concierge turn so that
 * singleton {@code @Tool} beans can apply ownership checks to the caller.
 * <p>
 * Tools are Spring singletons shared across requests, but AI tool-calling happens
 * synchronously on the request thread, so a {@link ThreadLocal} is the correct scope —
 * the same approach already used by {@link ToolInvocationTracker}. The value must always
 * be cleared in a {@code finally} block by the code that set it.
 */
@Component
public class ToolCallerContext {

    private static final ThreadLocal<String> CALLER = new ThreadLocal<>();

    /** Binds the caller for the current thread. A null or blank subject is treated as anonymous. */
    public void setCaller(String userId) {
        if (userId == null || userId.isBlank()) {
            CALLER.remove();
        } else {
            CALLER.set(userId);
        }
    }

    /** @return the authenticated subject, or {@code null} when the turn is anonymous. */
    public String getCaller() {
        return CALLER.get();
    }

    public void clear() {
        CALLER.remove();
    }
}
