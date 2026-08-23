# 10.1 · Autopilot vs Manual Mode — Severity-Based Decision Routing (draft)

> 🧭 This extends 10 · AI Railway Operations Agent. It replaces a single global autonomy dial with **two named operating modes**, each gated by a **deterministic severity classifier** — so the AI gets to act fast on routine decisions while humans stay firmly in the loop for anything that actually matters.


## The core idea

Instead of one autonomy level for every decision, every AI proposal first gets tagged with a **severity tier**, and that tier — combined with the currently active mode — decides whether it executes immediately or waits for a human. This directly reduces approval-queue fatigue (the thing that makes AI recommendations get rubber-stamped or ignored) without weakening the AI-never-bypasses-determinism rule from page 03.

> 🔒 **Critical design choice:** severity is assigned by a **deterministic rules component** (the Severity Classifier), not by the LLM's own self-assessment. An AI model grading its own risk is exactly the kind of soft authority page 03 exists to prevent. The classifier reads objective inputs — not the AI's opinion of itself.


## Severity tiers

| **Tier** | **Definition** | **Example decisions** |
| --- | --- | --- |
| Critical | Safety-relevant, hard/costly to reverse, touches junction or single-track safety constraints, or affects many trains at once | Emergency stop · safety-driven sideline · network reroute affecting 5+ trains · terminating a train mid-journey |
| High | Meaningful passenger/network impact, reversible, single-train or small-cluster blast radius | Hold a train >10 min · platform change for a high-priority train · dispatch reorder at a busy junction |
| Medium | Local, reversible, limited blast radius | Hold a train ≤10 min · minor platform reassignment · priority nudge within the same tier |
| Low | Routine, well-precedented, minimal impact | Predicted-delay update · minor dwell adjustment · informational recommendation logged for visibility only |

## Classification inputs (deterministic, auditable)

Number of affected trains · reversibility of the action · estimated passenger impact · proximity to safety-critical infrastructure (junction / single-track section) · financial/SLA impact · historical precedent confidence (may be informed by 10.2's retrieval layer, but the final tier assignment is still rule-based, never an LLM self-rating).


## Mode × severity approval matrix

| **Severity** | **Autopilot Mode** | **Manual Mode** |
| --- | --- | --- |
| Critical | Human approval required | Human approval required |
| High | Auto-executed | Human approval required |
| Medium | Auto-executed | Auto-executed |
| Low | Auto-executed | Auto-executed |
> ✅ Notice Critical **always** requires a human, in both modes. Autopilot never reaches the old Level 5 ("fully autonomous") from page 10 — it just widens self-execution from Medium/Low (Manual) to High+Medium/Low (Autopilot). The hard "never Level 5" rule from page 10 still holds exactly as written.


## Decision routing flow

```mermaid
flowchart TD
    A[AI Proposal] --> B[Deterministic Rules & Constraint Validation]
    B --> C{Severity Classifier}
    C -->|Critical| G[Human Approval Queue]
    C -->|High| D{Active Mode?}
    C -->|Medium or Low| E[Auto-Execute]
    D -->|Autopilot| E
    D -->|Manual| G
    G -->|Approved| F[Execute]
    G -->|Rejected| H[Discard + Audit]
    E --> F
    F --> K[Kafka Event]
    K --> L[Audit Trail]
```


## Autopilot trust circuit breaker

> ⚡ Autopilot earns trust continuously, not once. If humans start **overriding or reversing** auto-executed actions above a configurable rate (e.g. >15% of a rolling 50-action window), the system **automatically downgrades Autopilot → Manual** for the affected scope and raises an alert — it doesn't wait for someone to notice degraded AI judgment.

```mermaid
flowchart LR
    A[Auto-Executed Action] --> B[Human reviews outcome later]
    B -->|Overridden/Reversed| C[Override Rate Tracker]
    B -->|Accepted| C
    C -->|Rate exceeds threshold| D[Auto-downgrade to Manual]
    D --> E[AIAutopilotDowngraded event]
    E --> F[Alert admins]
    C -->|Rate within bounds| G[Autopilot continues]
```

Scope the circuit breaker narrowly where useful — e.g. per station, per decision type, or platform-wide — so one noisy junction doesn't force the whole network back to Manual.


## Gradual rollout, not a single switch

Recommend enabling Autopilot **scoped** first (e.g. one region, or only Medium/Low-severity decision types) before widening it — same instinct as a canary deploy. The mode/severity model already supports this: `AI_MODE_CONFIGURE` can be applied per scope, not only globally.


## New platform surface this introduces

| **Category** | **Additions** |
| --- | --- |
| Permissions | `AI_MODE_CONFIGURE`, `AI_AUTOPILOT_TOGGLE`, `AI_AUTOPILOT_OVERRIDE` |
| Events | `AIModeChanged`, `AISeverityClassified`, `AIActionAutoExecuted`, `AIActionQueuedForApproval`, `AIAutopilotDowngraded` |
| Data model | `AIRecommendation.severity`, `AIRecommendation.mode`, `AIRecommendation.autoExecuted`; new `AutopilotCircuitBreakerState` entity |

## UI impact (see 14 · Simulation Control Center)

A prominent **Autopilot / Manual toggle** with current-mode indicator in the AI Operations Center · the approval queue now filters to only what the active mode actually routes to humans (Critical-only in Autopilot, Critical+High in Manual) · a circuit-breaker banner when Autopilot has been auto-downgraded, with the reason and override rate shown · a per-severity action count widget so operators can see how much the AI is actually doing without being asked.

