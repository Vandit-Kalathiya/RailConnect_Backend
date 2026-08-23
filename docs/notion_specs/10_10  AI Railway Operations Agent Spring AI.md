# 10 · AI Railway Operations Agent (Spring AI)

> 🔗 Built on **Spring AI**. Read 03 first — this page is that principle made concrete in tooling and UI. Detailed sub-designs live on their own pages: **19 · Autopilot vs Manual** (severity routing) and **21 · Semantic Memory & RAG (Qdrant)** — this page stays the entry point, not a third copy of that detail.


## What the agent does

Monitors operational state · analyzes delays · detects anomalies · predicts delay propagation · detects conflicts · proposes/executes dispatch actions · explains decisions · generates incident summaries · assists administrators.


## READ and WRITE tools — separated, and this is the complete list

| **READ tools** | **WRITE tools — always policy + rules validated (19)** |
| --- | --- |
| `getTrainStatus`, `getTrackStatus`, `getStationStatus`, `getPlatformStatus`, `getActiveDelays`, `getConflicts`, `getTrainSchedule`, `getNearbyTrains`, `calculateConflictImpact`, `getHistoricalIncidents`, `searchOperationalHistory` (21), `simulateAction` | `holdTrain`, `releaseTrain`, `assignPlatform`, `changePriority`, `rerouteTrain`, `applyOperationalDelay`, `recommendDispatchAction` |

## Emergency control: AI Pause / Safe Mode

> 🛑 Independent of the Autopilot/Manual mode setting (19), a single **AI Pause / Safe Mode** switch immediately stops all autonomous execution platform-wide — every proposal, regardless of severity, routes to human review until explicitly resumed. This is the "big red button," separate from and faster than the per-category Autopilot downgrade in 19; it needs its own permission (`AI_EMERGENCY_PAUSE`) and its own prominent control in the Control Center (14).


## Recommendation → execution pipeline

```mermaid
sequenceDiagram
    participant State as Simulation State
    participant Detect as Anomaly Detection
    participant Agent as Spring AI Agent
    participant Tool as Tool Call
    participant Data as Operational Data
    participant Rules as Deterministic Rules Engine
    participant Valid as Constraint Validation
    participant Cmd as Simulation Command
    participant Upd as State Update
    participant K as Kafka Event
    participant Dash as Dashboard

    State->>Detect: Continuous monitoring
    Detect->>Agent: Anomaly flagged (e.g. potential conflict)
    Agent->>Tool: getConflictDetails()
    Tool->>Data: Query operational state
    Data-->>Agent: Train A (Priority 10, ETA 10:12), Train B (Priority 5, ETA 10:13)
    Agent->>Rules: Propose: hold Train B for 4 min
    Rules->>Valid: Track availability, station capacity, safety constraints
    Valid-->>Rules: Valid
    Rules->>Cmd: Action approved (subject to 19's severity/mode gate)
    Cmd->>Upd: Execute hold
    Upd->>K: Publish TrainHeld
    K->>Dash: Dashboard updates
```


## Human approval contract

Every approval request carries: `decisionId, agentId, model, promptVersion, mode, severity, affected trains/resources, proposedAction, rationale, evidence, retrievedContext (21), expectedImpact, simulationDryRunResult, alternativesConsidered, expiry, approver, auditMetadata`. A stale approval (state changed since it was queued) is revalidated or rejected, never executed blind.


## AI audit trail

Every decision records: `decisionId, agentId, model, promptVersion, mode, severity, inputContextRefs, toolCalls, retrievedDocuments (21), proposal, validationResult, simulationResult, approvalState, finalAction, timestamp, simulationId`. No sensitive data stored beyond what's operationally necessary.


## Failure handling

If the LLM, RAG retrieval (21), the policy engine (19), or required operational data is unavailable, the agent fails **closed** — falls back to recommendation/manual review, never executes autonomously on stale or partial information. A RAG failure is never treated as permission to execute.


## Implementation plan

1. Implement `DecisionProposal` as a strict structured contract (full class shape in **16 · Implementation Roadmap & LLD**).
1. Implement the deterministic `SeverityClassifier` and `AutonomyPolicyService` (19) before enabling any autonomous writes.
1. Add `ApprovalWorkflowService` with expiry and stale-state revalidation.
1. Implement WRITE tools as allow-listed commands, never direct repository mutations.
1. Require `simulateAction()` dry-run validation before autonomous writes where feasible.
1. Add Spring AI tool calling with explicit allow-listed tools only.
1. Build the RAG ingestion + retrieval pipeline against Qdrant (21) — **including the historical-data cold-start seeding step**: before the simulation engine starts for the first time (or against a fresh environment), a bootstrap script generates/backfills historical incident, decision, and policy records and ingests them into Qdrant, so the agent isn't reasoning from an empty semantic memory on day one. See `RagColdStartRunner` in 16.
1. Add the InfluxDB telemetry writer (20) and retention/downsampling policies.
1. Add Kafka events for proposals, approvals, executions, and outcomes.
1. Add dashboard queues for Critical/High approvals, a live Autopilot activity feed, and the AI Pause / Safe Mode control (14).
1. Add replay-based tests proving identical inputs produce deterministic rule outcomes.
1. Enable Autopilot gradually: Low → Medium → High; Critical remains approval-gated, always (19).
