# 19 · Autopilot vs Manual — Severity-Based Decision Routing

> 💡 **Your idea, formalized.** Refines the old Level 0–5 autonomy model (page 10) into two named operating modes — **Manual** and **Autopilot** — with approval routing driven by a **deterministic severity classification**, not by which level a slider happens to be set to. The goal: cut approval fatigue on routine decisions while keeping a hard, non-negotiable human floor under anything that matters.


## The core rule

> 🔒 **Critical-severity decisions always require human approval, in both modes, no exceptions.** This is what keeps Autopilot consistent with 03 · AI Never Bypasses Determinism — Autopilot removes approval *friction*, it never removes the approval *floor*. Full autonomy (old Level 5) remains impossible by construction.


## Two modes

| **Mode** | **Behavior** | **Who uses it** |
| --- | --- | --- |
| **Manual** | Agent auto-executes Medium and Low severity actions after passing validation. Critical **and** High require human approval. | Default for new operators, training environments, and early rollout |
| **Autopilot** | Agent auto-executes High, Medium, and Low severity actions after passing validation. Only Critical requires human approval. | Experienced operators once trust in the agent's track record is established (see Autopilot Health Guard, below) |

## Severity tiers — what belongs in each

| **Tier** | **Definition** | **Example decisions** |
| --- | --- | --- |
| **Critical** | Safety-relevant, large blast radius, poorly reversible, or materially deviates from historical precedent | Junction override under contested priority, holding a high-priority train past a configured threshold, any action affecting 5+ downstream trains, any action the classifier can't confidently score |
| **High** | Real operational impact, moderate blast radius, generally reversible | Platform reassignment for a priority train, priority change affecting 2–4 downstream trains, delay injection above the historical norm for that route |
| **Medium** | Routine operational adjustment, small blast radius, easily reversible | Single-train hold under the configured threshold, minor platform reassignment with no downstream conflict, delay injection within historical norms |
| **Low** | Read-only or negligible-impact | Recommendation logging, informational congestion prediction, routine dwell-time micro-adjustment already within normal variance |

## Approval matrix

|  | **Manual mode** | **Autopilot mode** |
| --- | --- | --- |
| Critical | 🔴 Human approval required | 🔴 Human approval required |
| High | 🔴 Human approval required | 🟢 Auto-executed |
| Medium | 🟢 Auto-executed | 🟢 Auto-executed |
| Low | 🟢 Auto-executed | 🟢 Auto-executed |

## Who assigns severity — and why it isn't the AI

> ⚠️ **Anti-gaming safeguard.** If the AI could label its own proposal's severity, it could (even unintentionally, through prompt drift or bad incentive alignment) learn to under-report severity to avoid approval friction. So severity is computed by a **separate, deterministic Severity Classification Engine** — plain rule evaluation, not a model call — using inputs the AI cannot directly control: affected-train count, cascade/blast-radius estimate from the Conflict Engine, resource type (junction/track safety-relevant vs. a simple single-train hold), reversibility, deviation from historical norms, and the AI's own stated confidence (used as an input signal, not as the final word — low confidence on a plausibly-Medium action escalates it to High).


## Extended decision pipeline

```mermaid
flowchart TD
    A[AI Proposal] --> B[Tool Schema Validation]
    B --> C[Permission Validation]
    C --> D[Railway Rule Validation]
    D --> E[Conflict Detection]
    E --> F[Simulation State Validation]
    F --> G[Severity Classification Engine]
    G --> H{Current Mode?}
    H -->|Manual| M{Severity?}
    H -->|Autopilot| P{Severity?}
    M -->|Critical or High| APPROVE1[Human Approval Queue]
    M -->|Medium or Low| EXEC1[Auto-Execute]
    P -->|Critical| APPROVE2[Human Approval Queue]
    P -->|High, Medium or Low| EXEC2[Auto-Execute]
    APPROVE1 --> EXEC3[Execution]
    APPROVE2 --> EXEC3
    EXEC1 --> EXEC3
    EXEC2 --> EXEC3
    EXEC3 --> AUDIT[Audit Event: mode + severity + autoExecuted]
```


## Autopilot Health Guard — automatic downgrade, not blind trust

> 🛡️ Autopilot isn't a one-way door. A background monitor watches Autopilot's own track record — rising average delay, rising conflict rate, or a spike in auto-executed decisions that a human later overrides/reverses — and **automatically drops the simulation back to Manual mode** if configured thresholds are breached, logging why. An operator can also switch modes manually at any time, or force one specific action *category* back to Manual-only even while the rest of Autopilot keeps running (e.g. "auto-execute everything except platform reassignments").


## Audit trail additions

Every AI action record (10 · AI Railway Operations Agent) now also carries: `mode` (MANUAL/AUTOPILOT), `severity` (CRITICAL/HIGH/MEDIUM/LOW), `autoExecuted` (boolean), `classifierInputs` (the raw signals that produced the severity score) — so any auto-executed decision is exactly as traceable as an approved one.


## Configuration

`simulation.ai.mode=MANUAL|AUTOPILOT` · `simulation.ai.severity.thresholds.*` (train-count, delay-minutes, and confidence cutoffs per tier, tunable without a redeploy) · `simulation.ai.autopilot.health-guard.enabled` · `simulation.ai.autopilot.health-guard.delay-spike-threshold` · `simulation.ai.autopilot.health-guard.override-rate-threshold`


## Implementation plan

1. Build the Severity Classification Engine as a standalone, deterministic, unit-testable component — no model calls inside it. Ship it running in **shadow mode** first (classifying every proposal, logging the result, changing nothing) so you can validate its output against real operator judgment before it drives any routing.
1. Add `mode` as a per-simulation setting; wire the approval-matrix branch into the existing validation pipeline (03/10) exactly at the point severity is known.
1. Extend the AI audit schema with the four new fields above.
1. Build the Autopilot Health Guard as a scheduled evaluator over recent audit records; start with conservative thresholds and a manual-only rollout of Autopilot mode before trusting it as a default.
1. Update the Control Center UI (14) with the mode toggle and severity-filtered queue — see that page for the UI-side detail.
