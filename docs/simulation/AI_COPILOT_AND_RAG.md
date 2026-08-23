# RailConnect — AI Dispatch Copilot, Semantic Memory & RAG

## 1. Architectural Philosophy: Deterministic AI Safety

In railway transit systems, safety is paramount. The RailConnect AI Copilot operates under a non-negotiable architectural invariant:
> **"AI Never Bypasses Determinism."**

1. AI models (LLMs, Spring AI advisors, embeddings) generate **recommendations only**.
2. Every recommendation MUST pass through the **`DeterministicSafetyValidator`** before execution.
3. If an AI suggestion attempts a priority inversion (e.g. holding a Rajdhani Express for a low-priority freight train without operational necessity), or violates headway safety rules, the system immediately **blocks the action** and alerts the operator.

---

## 2. RAG & Vector Semantic Memory (Qdrant)

The AI Copilot utilizes **Qdrant Vector Database** (`operational_memory` collection) to retrieve historical resolutions for railway operational incidents.

```mermaid
graph TD
    Incident[Operational Incident / Delay Event] --> RAG[DispatchRAGService]
    RAG --> Embeddings[Spring AI Embedding Model]
    Embeddings --> Qdrant[(Qdrant Vector DB)]
    Qdrant --> Precedents[Top-K Historical Resolutions]
    Precedents --> Advisor[AIDispatchAdvisor]
    Advisor --> Rec[AI Dispatch Recommendation]
    Rec --> Validator{Deterministic Safety Validator}
    Validator -->|Passed| Execution[Command Bus / Autopilot]
    Validator -->|Failed| Alert[Rejected: Safety Invariant Violation]
```

---

## 3. Autopilot vs. Manual Routing Decision Matrix

The `DecisionRouter` partitions incidents by severity:

| Severity | Contention Type | Routing Decision | Execution Model |
| :--- | :--- | :--- | :--- |
| **LOW** | Minor platform reassignment (<5 min) | **AUTOPILOT** | Auto-executed by system after passing deterministic safety |
| **MEDIUM** | Crossing hold (5–15 min) | **DISPATCHER_REVIEW** | Presented to operator with confidence score and RAG rationale |
| **HIGH** | Major corridor signal breakdown (>15 min) | **MANUAL_OVERRIDE** | Requires explicit two-operator sign-off |
| **CRITICAL**| Derailment / Track outage | **EMERGENCY_HALT** | Instant system-wide emergency halt & alert broadcast |

---

## 4. API Endpoints

### 4.1 Index an Operational Incident
- **Endpoint:** `POST /api/v1/simulations/{id}/ai/incidents/index`
- **Payload:** Incident summary, cause, section code, and applied resolution.

### 4.2 Query RAG Precedents
- **Endpoint:** `GET /api/v1/simulations/{id}/ai/rag/precedents?query={incidentDescription}&topK=5`

### 4.3 Evaluate Dispatch Recommendation
- **Endpoint:** `POST /api/v1/simulations/{id}/ai/evaluate`
