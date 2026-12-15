package com.railconnect.insight_service.ai.policy;

import com.railconnect.insight_service.ai.tools.RailwayTools;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Resolves which tools may be attached to a turn, given its intent.
 * <p>
 * This is an allowlist, not a denylist: an intent with no entry receives no tools, so a newly
 * added tool is unavailable until it is deliberately mapped. The previous behaviour attached every
 * tool to every turn, which granted a policy question the same capabilities as a booking lookup.
 */
@Service
public class AiToolPolicy {

    private static final Logger log = LoggerFactory.getLogger(AiToolPolicy.class);

    private final RailwayTools railwayTools;
    private final Map<AiIntent, Set<String>> allowedToolsByIntent;

    public AiToolPolicy(RailwayTools railwayTools) {
        this.railwayTools = railwayTools;
        this.allowedToolsByIntent = STATIC_POLICY;
        validateAgainstRegisteredTools();
    }

    /**
     * Tool names must match the {@code @Tool} method names on {@link RailwayTools} exactly.
     * A typo here silently disables the allowlist entry, so {@link #validateAgainstRegisteredTools}
     * fails fast on a mismatch.
     */
    private static Map<AiIntent, Set<String>> buildPolicy() {
        Map<AiIntent, Set<String>> policy = new EnumMap<>(AiIntent.class);

        policy.put(AiIntent.TRAIN_SEARCH, Set.of("searchTrainSchedules", "checkSeatAvailability", "searchStationsByCity"));
        // Only schedule search exists today; there is no live running-status tool, so this intent
        // is deliberately empty rather than pointing at a tool that does not exist.
        policy.put(AiIntent.TRAIN_STATUS, Set.of());
        policy.put(AiIntent.STATION_INFO, Set.of("getStationDetails", "searchStationsByCity"));
        // Booking state is private and ownership-checked inside the tool itself.
        policy.put(AiIntent.BOOKING_PNR, Set.of("checkPnrStatus", "getMyBookings"));
        // Policy answers come from curated RAG content; no live tool is appropriate.
        policy.put(AiIntent.RAILWAY_POLICY, Set.of());
        policy.put(AiIntent.OUT_OF_SCOPE, Set.of());

        return policy;
    }

    /**
     * The tool methods actually declared on {@link RailwayTools}. Kept explicit so a rename in the
     * tool class is caught by {@link #validateAgainstRegisteredTools()} rather than silently
     * turning an allowlist entry into a no-op.
     * <p>
     * Public so the workflow registry can validate its own allowlists against the same list, rather
     * than maintaining a second definition of "the known tools" that could drift from this one.
     */
    public static Set<String> registeredToolNames() {
        return Set.of("searchTrainSchedules", "checkSeatAvailability", "checkPnrStatus",
                "getMyBookings", "getStationDetails", "searchStationsByCity");
    }

    /**
     * @throws IllegalStateException when the policy references a tool that does not exist, or fails
     *         to cover a registered tool. Called at startup so misconfiguration is a boot failure,
     *         not a runtime hole.
     */
    void validateAgainstRegisteredTools() {
        Set<String> registered = registeredToolNames();
        Set<String> mapped = allowedToolsByIntent.values().stream()
                .flatMap(Set::stream)
                .collect(java.util.stream.Collectors.toSet());

        Set<String> unknown = new java.util.HashSet<>(mapped);
        unknown.removeAll(registered);
        if (!unknown.isEmpty()) {
            throw new IllegalStateException(
                    "AI tool policy references tools that are not declared on RailwayTools: " + unknown);
        }

        Set<String> uncovered = new java.util.HashSet<>(registered);
        uncovered.removeAll(mapped);
        if (!uncovered.isEmpty()) {
            throw new IllegalStateException(
                    "AI tool policy does not map these registered tools to any intent: " + uncovered);
        }
    }

    /** @return the tool names permitted for the intent; empty when none are. */
    public Set<String> allowedToolNames(AiIntent intent) {
        return allowedToolsByIntent.getOrDefault(intent, Set.of());
    }

    /**
     * Static allowlist lookup for {@code @Tool} beans, which are singletons and cannot depend on
     * this policy bean without creating a cycle. Uses the same policy table as the instance method,
     * so the attached-tool decision and the execution-time check can never disagree.
     */
    public static boolean isToolAllowedFor(AiIntent intent, String toolName) {
        if (intent == null || toolName == null) {
            return false;
        }
        return STATIC_POLICY.getOrDefault(intent, Set.of()).contains(toolName);
    }

    /** Single source of truth for the allowlist, shared by instance and static lookups. */
    private static final Map<AiIntent, Set<String>> STATIC_POLICY = buildPolicy();

    /**
     * @return the tool beans to attach for this intent, in a stable order.
     *         An empty array means the turn runs with no tools.
     */
    public Object[] toolsFor(AiIntent intent) {
        Set<String> allowed = allowedToolNames(intent);
        if (allowed.isEmpty()) {
            log.debug("Intent {} is permitted no tools; running the turn without tool access.", intent);
            return new Object[0];
        }
        // RailwayTools is a single bean exposing multiple @Tool methods, so the allowlist is
        // enforced by the intent->name mapping above and applied at the tool-method level.
        List<Object> tools = new ArrayList<>();
        if (railwayTools != null && !allowed.isEmpty()) {
            tools.add(railwayTools);
        }
        return tools.toArray();
    }

    /**
     * @return true when the named tool may run for this intent. Tool methods call this before
     *         performing any I/O, so an unattached tool cannot be invoked by a crafted prompt.
     */
    public boolean isToolAllowed(AiIntent intent, String toolName) {
        return allowedToolNames(intent).contains(toolName);
    }
}
