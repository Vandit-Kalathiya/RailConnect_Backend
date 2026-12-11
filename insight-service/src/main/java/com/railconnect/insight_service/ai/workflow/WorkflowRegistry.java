package com.railconnect.insight_service.ai.workflow;

import com.railconnect.insight_service.ai.policy.AiToolPolicy;
import com.railconnect.insight_service.ai.tools.RailwayTools;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The registry of approved workflows (T22 / Notion Feature 05).
 * <p>
 * A workflow that is not registered cannot run. This is the point: the set of multi-step agentic
 * behaviours the platform permits is a reviewed list, not whatever a caller asks for.
 * <p>
 * Every declared tool name is validated against the real {@code @Tool} methods at startup. A typo
 * would otherwise mean a workflow that always fails at the step that needed the tool — discovered in
 * production rather than at boot.
 */
@Component
public class WorkflowRegistry {

    private static final Logger log = LoggerFactory.getLogger(WorkflowRegistry.class);

    /** The known tool names, resolved once so post-startup validation needs no RailwayTools reference.
     *  Kept in step with {@link AiToolPolicy#registeredToolNames()}, the single source of truth. */
    private static final Set<String> REAL_TOOL_NAMES = AiToolPolicy.registeredToolNames();

    private final Map<String, WorkflowDefinition> definitions = new LinkedHashMap<>();

    public WorkflowRegistry(RailwayTools railwayTools) {
        Set<String> realTools = discoverToolNames(railwayTools);

        register(new WorkflowDefinition(
                "disruption-assessment",
                "1.0.0",
                "Assess a disruption, find alternatives, and explain the timeline impact.",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.tool("check disruption", "searchTrainSchedules"),
                        WorkflowDefinition.StepDefinition.tool("check seats", "checkSeatAvailability"),
                        WorkflowDefinition.StepDefinition.model("summarise alternatives"),
                        WorkflowDefinition.StepDefinition.model("explain timeline impact")),
                Set.of("searchTrainSchedules", "checkSeatAvailability", "getStationDetails"),
                6,
                30_000L,
                20_000L,
                50_000L,
                false));

        register(new WorkflowDefinition(
                "journey-status-explanation",
                "1.0.0",
                "Explain the current status of a passenger's journey.",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.tool("resolve station", "getStationDetails"),
                        WorkflowDefinition.StepDefinition.model("explain status")),
                Set.of("getStationDetails"),
                4,
                15_000L,
                8_000L,
                20_000L,
                false));

        validateToolNames(discoverToolNames(railwayTools));
        log.info("Workflow registry initialised with {} approved workflow(s): {}",
                definitions.size(), definitions.keySet());
    }

    /** Registers a workflow. Re-registering the same id replaces it, which is how a new version ships. */
    public final void register(WorkflowDefinition definition) {
        definitions.put(definition.workflowId(), definition);
    }

    /**
     * Registers a workflow, validating its tool references first.
     * <p>
     * Used for definitions added after startup, where a bad tool name would otherwise only surface
     * when the workflow reached the step that needed it.
     */
    public void registerValidated(WorkflowDefinition definition) {
        validateToolNames(java.util.List.of(definition), REAL_TOOL_NAMES);
        register(definition);
    }

    /** Looks up an approved workflow. */
    public Optional<WorkflowDefinition> find(String workflowId) {
        return Optional.ofNullable(definitions.get(workflowId));
    }

    /** Every approved workflow. */
    public java.util.Collection<WorkflowDefinition> all() {
        return java.util.List.copyOf(definitions.values());
    }

    /**
     * The tool names a workflow may reference.
     * <p>
     * Taken from {@link AiToolPolicy}, which is the single source of truth for the tools that exist.
     * An earlier version of this method reflected over {@code @Tool} annotations, but those
     * annotations carry only a {@code description} — the tool name is the Java method name — so
     * reflection found nothing and every workflow failed validation. Reusing the policy keeps one
     * definition of "the known tools" rather than two that can disagree.
     */
    static Set<String> discoverToolNames(RailwayTools railwayTools) {
        return AiToolPolicy.registeredToolNames();
    }

    /**
     * Fails startup when a workflow names a tool that does not exist.
     * <p>
     * A workflow referencing a non-existent tool would run until it reached that step and then fail,
     * which is far harder to diagnose than a refusal to start.
     */
    private void validateToolNames(Set<String> realTools) {
        validateToolNames(definitions.values(), realTools);
    }

    private void validateToolNames(java.util.Collection<WorkflowDefinition> toValidate, Set<String> realTools) {
        for (WorkflowDefinition definition : toValidate) {
            for (String tool : definition.allowedTools()) {
                if (!realTools.contains(tool)) {
                    throw new IllegalStateException(
                            "Workflow '%s' allows unknown tool '%s'. Known tools: %s".formatted(
                                    definition.workflowId(), tool, realTools));
                }
            }
            for (WorkflowDefinition.StepDefinition step : definition.steps()) {
                if (step.toolName() != null && !realTools.contains(step.toolName())) {
                    throw new IllegalStateException(
                            "Workflow '%s' step '%s' references unknown tool '%s'. Known tools: %s".formatted(
                                    definition.workflowId(), step.name(), step.toolName(), realTools));
                }
            }
        }
    }
}
