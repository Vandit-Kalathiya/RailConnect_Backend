# 03 · Architectural Principle — AI Never Bypasses Determinism

> 🔒 This is the single most important rule in the entire simulation platform. Every other design decision defers to it.


## The required pipeline

```mermaid
flowchart TD
    AI["AI: Recommendation / Prediction / Optimization"] --> RULES["Deterministic Rules & Constraint Validation"]
    RULES --> ENGINE["Simulation / Operations Engine"]
    ENGINE --> STATE["State Change"]
    STATE --> KAFKA["Kafka Event"]
    KAFKA --> STORE["Redis / PostgreSQL"]
    STORE --> WS["WebSocket / SSE"]
    WS --> DASH["Live Dashboard"]
```


## What the AI may recommend

Add delay · hold train · change priority · use siding · reorder dispatch · adjust timetable · predict congestion · predict delay propagation · recommend alternate platform · recommend conflict resolution.


## What the AI must never do

> 🚫 Directly mutate simulation state. Every AI action — with no exceptions — passes through the full validation pipeline below before execution.


## Every AI action's required path

```mermaid
flowchart LR
    A[AI Proposal] --> B[Tool Schema Validation]
    B --> C[Permission Validation]
    C --> D[Railway Rule Validation]
    D --> E[Conflict Detection]
    E --> F[Simulation State Validation]
    F --> G[Action Approval]
    G --> H[Execution]
    H --> I[Audit Event]
```


## Layers of authority

| **Layer** | **Role** |
| --- | --- |
| AI model | Advisor + Predictor + Reasoning layer only |
| Simulation engine | Source of truth for what's happening |
| Database / state engine | Authoritative state |
| Deterministic rules engine | Safety / constraint authority |
See **10 · AI Railway Operations Agent** for tooling, autonomy levels, and audit design built on top of this principle.


---


## 🔐 Governance Extension — Autopilot, Manual Mode & AI Decision Policy

The original rule remains authoritative: **AI never directly mutates simulation state**. The new autonomy modes only decide whether a validated proposal waits for human approval; they do not remove deterministic validation. fileciteturn17file0


### Policy matrix

| Mode | Critical | High | Medium | Low |
| --- | --- | --- | --- | --- |
| **Autopilot** | Human approval | Auto-execute after validation | Auto-execute after validation | Auto-execute after validation |
| **Manual** | Human approval | Human approval | Auto-execute after validation | Auto-execute after validation |
Severity must be computed by deterministic policy logic using impact, safety-rule relevance, number of affected trains, expected cascade, resource/infrastructure impact, reversibility, confidence and blast radius. The LLM cannot lower severity to bypass approval.


### Mandatory fail-safe

If policy evaluation, validation, required state, RAG retrieval or the LLM is unavailable, the system fails closed to **recommendation/manual review**. No autonomous write is allowed.


### Decision pipeline

```mermaid
flowchart LR
    A["AI proposal"] --> B["Schema validation"]
    B --> C["Permission validation"]
    C --> D["Severity classification"]
    D --> E["Mode policy"]
    E -->|"Approval required"| F["Human approval"]
    E -->|"Auto-execute"| G["Rules + conflict validation"]
    F --> G
    G --> H["Simulation dry-run"]
    H --> I["Execute command"]
    I --> J["Audit + Kafka event"]
```

Every approval must be revalidated against current simulation state before execution to prevent stale approvals.

