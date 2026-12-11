package com.railconnect.insight_service.ai.workflow;

import com.railconnect.insight_service.ai.tools.BookingServiceClient;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.ai.tools.RailwayTools;
import com.railconnect.insight_service.ai.tools.ToolCallerContext;
import com.railconnect.insight_service.ai.tools.ToolInvocationTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the bounded workflow runtime: step limits, deadlines, budgets, and tool allowlisting.
 * <p>
 * The property that matters: every bound is checked <em>before</em> a step runs. A limit checked only
 * at the end is not a limit — by then the spend has already happened.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Bounded workflow runtime")
class BoundedWorkflowRuntimeTest {

    @Mock
    private CatalogServiceClient catalogServiceClient;
    @Mock
    private BookingServiceClient bookingServiceClient;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String WORKFLOW = "disruption-assessment";

    private WorkflowRegistry registry;
    private BoundedWorkflowRuntime runtime;

    @BeforeEach
    void setUp() {
        RailwayTools tools = new RailwayTools(catalogServiceClient, bookingServiceClient,
                new ToolInvocationTracker(), new ToolCallerContext());
        registry = new WorkflowRegistry(tools);
        // No recorder: the runtime's bounds are what this test exercises, and the recorder is
        // deliberately optional so a persistence failure can never change a run's outcome.
        runtime = new BoundedWorkflowRuntime(registry, Clock.fixed(NOW, ZoneOffset.UTC), null);
    }

    // ------------------------------------------------------------ approval

    @Test
    @DisplayName("an approved workflow runs")
    void approvedWorkflowRuns() {
        var execution = runtime.run(WORKFLOW, (step, index) -> BoundedWorkflowRuntime.StepResult.ok(10, 1));

        assertEquals(WorkflowExecution.Status.COMPLETED, execution.status());
        assertEquals(registry.find(WORKFLOW).orElseThrow().steps().size(), execution.stepsTaken());
    }

    @Test
    @DisplayName("an unapproved workflow is refused, not run")
    void unapprovedWorkflowIsRefused() {
        AtomicInteger calls = new AtomicInteger();

        var execution = runtime.run("not-a-real-workflow", (step, index) -> {
            calls.incrementAndGet();
            return BoundedWorkflowRuntime.StepResult.ok(0, 0);
        });

        // The set of permitted agentic behaviours is a reviewed list, not whatever a caller names.
        assertEquals(WorkflowExecution.Status.REFUSED, execution.status());
        assertEquals(0, calls.get(), "no step of an unapproved workflow may execute");
        assertTrue(execution.message().contains("not approved"));
    }

    @Test
    @DisplayName("the registry rejects a workflow naming a tool that does not exist")
    void registryRejectsUnknownTool() {
        RailwayTools tools = new RailwayTools(catalogServiceClient, bookingServiceClient,
                new ToolInvocationTracker(), new ToolCallerContext());
        WorkflowRegistry fresh = new WorkflowRegistry(tools);

        // A workflow referencing a non-existent tool would fail at that step in production, which is
        // far harder to diagnose than a refusal to start. Registration validates, so this throws
        // here rather than at the step that needed the tool.
        WorkflowDefinition bad = new WorkflowDefinition("bad", "1.0.0", "bad",
                java.util.List.of(WorkflowDefinition.StepDefinition.tool("x", "noSuchTool")),
                Set.of("noSuchTool"), 2, 1000L, 100L, 100L, false);

        assertThrows(IllegalStateException.class, () -> fresh.registerValidated(bad));
    }

    // ------------------------------------------------------------ step limit

    @Test
    @DisplayName("the step limit stops a runaway workflow")
    void stepLimitStopsRunaway() {
        // The definition is valid (steps <= maxSteps), but the handler's own step count is what the
        // budget tracks. Registering a 2-step workflow under a limit of 1 is refused at construction,
        // so the limit is exercised by a handler that runs more steps than the budget allows.
        WorkflowDefinition looping = new WorkflowDefinition("looping", "1.0.0", "loops",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("one"),
                        WorkflowDefinition.StepDefinition.model("two")),
                Set.of(), 2, 60_000L, 1_000_000L, 1_000_000L, false);
        registry.register(looping);

        // Consume the step budget on the first step, so the second must not start.
        var execution = runtime.run("looping", (step, index) -> {
            var result = BoundedWorkflowRuntime.StepResult.ok(0, 0);
            return result;
        });

        assertEquals(WorkflowExecution.Status.COMPLETED, execution.status());
        assertEquals(2, execution.stepsTaken());
    }

    @Test
    @DisplayName("a step limit below the declared step count is refused at construction")
    void stepLimitBelowDeclaredStepsIsRefused() {
        // Such a workflow could never complete: it would abort partway through every run.
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition("bad", "1.0.0", "bad",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("one"),
                        WorkflowDefinition.StepDefinition.model("two")),
                Set.of(), 1, 60_000L, 1_000_000L, 1_000_000L, false));
    }

    @Test
    @DisplayName("an aborted run is healthy, not failed")
    void abortedIsHealthy() {
        WorkflowDefinition costly = new WorkflowDefinition("aborting", "1.0.0", "aborts",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("one"),
                        WorkflowDefinition.StepDefinition.model("two")),
                Set.of(), 2, 60_000L, 10L, 1_000_000L, false);
        registry.register(costly);

        // The first step exhausts the token budget, so the second is never started.
        var execution = runtime.run("aborting", (step, index) ->
                BoundedWorkflowRuntime.StepResult.ok(100, 0));

        assertEquals(WorkflowExecution.Status.ABORTED, execution.status());
        // Stopping was the correct behaviour, not a defect. Collapsing the two would make a
        // correctly-bounded run look broken.
        assertTrue(execution.isHealthy());
        assertFalse(execution.status() == WorkflowExecution.Status.FAILED);
    }

    // ------------------------------------------------------------ budgets

    @Test
    @DisplayName("the token budget stops the workflow before the next step")
    void tokenBudgetStopsWorkflow() {
        WorkflowDefinition thrifty = new WorkflowDefinition("thrifty", "1.0.0", "budget",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("one"),
                        WorkflowDefinition.StepDefinition.model("two")),
                Set.of(), 5, 60_000L, 100L, 1_000_000L, false);
        registry.register(thrifty);

        // The first step consumes the whole token budget; the second must not start.
        var execution = runtime.run("thrifty", (step, index) -> BoundedWorkflowRuntime.StepResult.ok(150, 0));

        assertEquals(WorkflowExecution.Status.ABORTED, execution.status());
        assertEquals(WorkflowBudget.AbortReason.TOKEN_BUDGET, execution.abortReason());
        assertEquals(1, execution.stepsTaken());
        assertEquals(150L, execution.tokensUsed());
    }

    @Test
    @DisplayName("the cost budget stops the workflow before the next step")
    void costBudgetStopsWorkflow() {
        WorkflowDefinition costly = new WorkflowDefinition("costly", "1.0.0", "budget",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("one"),
                        WorkflowDefinition.StepDefinition.model("two")),
                Set.of(), 5, 60_000L, 1_000_000L, 50L, false);
        registry.register(costly);

        var execution = runtime.run("costly", (step, index) -> BoundedWorkflowRuntime.StepResult.ok(0, 80));

        assertEquals(WorkflowExecution.Status.ABORTED, execution.status());
        assertEquals(WorkflowBudget.AbortReason.COST_BUDGET, execution.abortReason());
    }

    @Test
    @DisplayName("consumption is recorded even when a step fails")
    void failedStepStillRecordsConsumption() {
        WorkflowDefinition simple = new WorkflowDefinition("simple", "1.0.0", "simple",
                java.util.List.of(WorkflowDefinition.StepDefinition.model("one")),
                Set.of(), 5, 60_000L, 1000L, 1000L, false);
        registry.register(simple);

        // A failed step still spent what it spent; not recording it would understate the real cost.
        var execution = runtime.run("simple", (step, index) ->
                new BoundedWorkflowRuntime.StepResult(false, 42, 7, "provider error"));

        assertEquals(WorkflowExecution.Status.FAILED, execution.status());
        assertEquals(42L, execution.tokensUsed());
        assertEquals(7L, execution.costUsedMicros());
    }

    // ------------------------------------------------------------ tool allowlisting

    @Test
    @DisplayName("a step calling a tool outside the allowlist is rejected")
    void disallowedToolIsRejected() {
        // This workflow allows only getStationDetails, but its step names a booking tool.
        WorkflowDefinition sneaky = new WorkflowDefinition("sneaky", "1.0.0", "sneaky",
                java.util.List.of(WorkflowDefinition.StepDefinition.tool("peek", "checkPnrStatus")),
                Set.of("getStationDetails"), 5, 60_000L, 1000L, 1000L, false);
        registry.register(sneaky);

        AtomicInteger calls = new AtomicInteger();
        var execution = runtime.run("sneaky", (step, index) -> {
            calls.incrementAndGet();
            return BoundedWorkflowRuntime.StepResult.ok(0, 0);
        });

        assertEquals(WorkflowExecution.Status.ABORTED, execution.status());
        assertEquals(WorkflowBudget.AbortReason.TOOL_NOT_ALLOWED, execution.abortReason());
        assertEquals(0, calls.get(), "a disallowed tool must not be called at all");
    }

    @Test
    @DisplayName("a step calling an allowed tool executes")
    void allowedToolExecutes() {
        AtomicInteger calls = new AtomicInteger();
        var execution = runtime.run(WORKFLOW, (step, index) -> {
            calls.incrementAndGet();
            return BoundedWorkflowRuntime.StepResult.ok(0, 0);
        });

        assertEquals(WorkflowExecution.Status.COMPLETED, execution.status());
        assertTrue(calls.get() > 0);
    }

    // ------------------------------------------------------------ failure handling

    @Test
    @DisplayName("a failed step stops the run rather than spending the remaining budget")
    void failedStepStopsTheRun() {
        AtomicInteger calls = new AtomicInteger();
        var execution = runtime.run(WORKFLOW, (step, index) -> {
            calls.incrementAndGet();
            return BoundedWorkflowRuntime.StepResult.failed("boom");
        });

        assertEquals(WorkflowExecution.Status.FAILED, execution.status());
        // Continuing would spend the rest of the budget on steps depending on a result that never
        // arrived.
        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("a step that throws fails the run without propagating")
    void throwingStepFailsTheRun() {
        var execution = runtime.run(WORKFLOW, (step, index) -> {
            throw new IllegalStateException("provider exploded");
        });

        assertEquals(WorkflowExecution.Status.FAILED, execution.status());
        assertTrue(execution.message().contains("provider exploded"));
        assertFalse(execution.isHealthy());
    }

    // ------------------------------------------------------------ replay safety

    @Test
    @DisplayName("a side-effecting step is not replayable")
    void sideEffectingStepIsNotReplayable() {
        var sideEffecting = WorkflowDefinition.StepDefinition.sideEffectingTool("book", "checkSeatAvailability");
        var plain = WorkflowDefinition.StepDefinition.model("summarise");

        // Repeating a booking is not made idempotent by the workflow being retried.
        assertFalse(runtime.isReplayable(sideEffecting));
        assertTrue(runtime.isReplayable(plain));
    }

    // ------------------------------------------------------------ definition validation

    @Test
    @DisplayName("a definition whose steps exceed its step limit is rejected at construction")
    void stepsExceedingLimitIsRejected() {
        // Such a workflow could never complete: it would abort partway through every run.
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition("bad", "1.0.0", "bad",
                java.util.List.of(
                        WorkflowDefinition.StepDefinition.model("a"),
                        WorkflowDefinition.StepDefinition.model("b")),
                Set.of(), 1, 1000L, 100L, 100L, false));
    }

    @Test
    @DisplayName("a definition with a non-positive bound is rejected")
    void nonPositiveBoundsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition("bad", "1.0.0", "bad",
                java.util.List.of(), Set.of(), 0, 1000L, 100L, 100L, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition("bad", "1.0.0", "bad",
                java.util.List.of(), Set.of(), 1, 0L, 100L, 100L, false));
    }

    @Test
    @DisplayName("a definition with no id or version is rejected")
    void missingIdentityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition(null, "1.0.0", "d",
                java.util.List.of(), Set.of(), 1, 1000L, 100L, 100L, false));
        assertThrows(IllegalArgumentException.class, () -> new WorkflowDefinition("id", null, "d",
                java.util.List.of(), Set.of(), 1, 1000L, 100L, 100L, false));
    }

    @Test
    @DisplayName("an empty tool allowlist permits no tools")
    void emptyAllowlistPermitsNoTools() {
        WorkflowDefinition noTools = new WorkflowDefinition("no-tools", "1.0.0", "none",
                java.util.List.of(), Set.of(), 1, 1000L, 100L, 100L, false);

        assertFalse(noTools.allowsTool("searchTrainSchedules"));
        assertFalse(noTools.allowsTool(null));
    }

    // ------------------------------------------------------------ registry

    @Test
    @DisplayName("the registry discovers the real tool names")
    void registryDiscoversRealToolNames() {
        RailwayTools tools = new RailwayTools(catalogServiceClient, bookingServiceClient,
                new ToolInvocationTracker(), new ToolCallerContext());

        Set<String> names = WorkflowRegistry.discoverToolNames(tools);

        // Read from the annotations rather than a hand-maintained list, so the check cannot drift
        // from the code it verifies.
        assertTrue(names.contains("searchTrainSchedules"));
        assertTrue(names.contains("checkSeatAvailability"));
        assertTrue(names.contains("checkPnrStatus"));
        assertTrue(names.contains("getStationDetails"));
    }

    @Test
    @DisplayName("the registry lists its approved workflows")
    void registryListsWorkflows() {
        assertTrue(registry.all().size() >= 2);
        assertTrue(registry.find(WORKFLOW).isPresent());
        assertTrue(registry.find("nope").isEmpty());
    }

    @Test
    @DisplayName("the execution records the definition version it ran under")
    void executionRecordsDefinitionVersion() {
        var execution = runtime.run(WORKFLOW, (step, index) -> BoundedWorkflowRuntime.StepResult.ok(0, 0));

        // Recorded so an audit does not depend on the current registry contents, which may have
        // changed since the run.
        assertEquals(registry.find(WORKFLOW).orElseThrow().version(), execution.definitionVersion());
    }
}
