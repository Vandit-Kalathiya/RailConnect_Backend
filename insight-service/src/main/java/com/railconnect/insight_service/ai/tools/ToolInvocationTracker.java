package com.railconnect.insight_service.ai.tools;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Records which {@code @Tool} methods were actually invoked by the LLM during a single
 * concierge turn, so the API response can report genuine tool usage instead of the
 * previous keyword-guessing heuristic.
 */
@Component
public class ToolInvocationTracker {

    private static final ThreadLocal<List<String>> INVOCATIONS = ThreadLocal.withInitial(ArrayList::new);

    public void record(String toolName) {
        INVOCATIONS.get().add(toolName);
    }

    public List<String> drain() {
        List<String> invoked = INVOCATIONS.get();
        List<String> copy = List.copyOf(invoked);
        invoked.clear();
        return copy;
    }

    public void reset() {
        INVOCATIONS.get().clear();
    }
}
