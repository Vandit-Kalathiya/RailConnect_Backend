# 10.2 · AI Semantic Memory — Vector DB & RAG Architecture (draft)

> 🧭 This extends 10 · AI Railway Operations Agent. It gives the agent semantic access to the platform's own history — past incidents, past dispatch decisions and their outcomes, operational playbooks — so it reasons from precedent instead of from the current tick alone.

> 🔒 RAG is a **read-only context enrichment layer**. Retrieved passages augment the prompt the AI reasons over — they never write state directly, and every resulting proposal still passes through the exact same deterministic validation pipeline from page 03. RAG makes the AI's *reasoning* better; it does not touch the *authority* boundary at all.


## What gets embedded (and what doesn't)

| **Embedded (semantic/historical knowledge)** | **Not embedded (stays authoritative, fetched via tools)** |
| --- | --- |
| Resolved delay incidents + their resolutions | Live train position / status |
| Past AI recommendations + human decisions + outcomes | Current track/platform occupancy |
| Operational playbooks and railway-rule documentation | Active conflicts |
| Station/junction operational notes | Current simulation clock state |
| Recurring per-train/per-route delay-cause patterns | Anything requiring up-to-the-second accuracy |
> 💡 The dividing line: semantic search is for **unstructured or historical** knowledge ("has something like this happened before, and what worked"). Anything that must be *current and authoritative* is still a direct tool call into Postgres/Redis/InfluxDB (11.1), never a vector-search result.


## Vector store choice

> ⚖️ **Recommendation: pgvector on the existing PostgreSQL.** It's an extension on infrastructure you already run and operate, avoids introducing a new datastore for launch scope (same "don't over-engineer" discipline as the rest of this platform), and is fully sufficient at the corpus size this system will have for a long time. **Documented upgrade path:** move to a dedicated vector DB (Qdrant, Milvus, or Weaviate) if the embedded corpus grows past roughly 5–10M vectors or retrieval latency/QPS genuinely outgrows pgvector — classify that as FUTURE, not REQUIRED.


## Ingestion pipeline (async, event-driven)

```mermaid
flowchart LR
    K[Kafka: TrainCompleted / AIActionAudited / ConflictResolved] --> C[Ingestion Consumer]
    C --> CH[Chunk & Normalize]
    CH --> EMB[Spring AI EmbeddingModel]
    EMB --> VS[(pgvector store)]
    VS --> META[Metadata: trainType, route, sectionId, severity, outcome]
```

Embeddings are generated **asynchronously** off the same Kafka events the rest of the platform already publishes (page 11) — this never sits on the hot path of an actual dispatch decision. Use Spring AI's `EmbeddingModel` abstraction so the embedding provider is swappable, the same way `ChatClient` keeps the LLM provider swappable elsewhere in the platform.


## Retrieval pipeline (in the AI Gateway's reasoning step)

```mermaid
sequenceDiagram
    participant Agent as Spring AI Agent
    participant RAG as Retrieval Advisor
    participant VS as pgvector Store
    participant Rules as Deterministic Rules Engine

    Agent->>RAG: Query: "conflict at Junction J-12, Train 12951 vs 22901"
    RAG->>VS: Embed query, similarity search + metadata filter (sectionId, trainType)
    VS-->>RAG: Top-k relevant past incidents + resolutions
    RAG-->>Agent: Augmented context injected into prompt
    Agent->>Agent: Reason over live tool data + retrieved precedent
    Agent->>Rules: Proposal (same pipeline as page 03/10)
    Rules-->>Agent: Approved / Rejected
```

Implemented as a Spring AI **Retrieval Advisor** (the framework's retrieval-augmentation pattern) wrapping the existing `ChatClient` call — it's an additive layer in front of the same AI Gateway from page 10, not a parallel path.


## Retrieval quality as a feedback loop

> 🔁 When a human **overrides or rejects** an AI recommendation that was informed by a retrieved precedent, record that as a negative signal against the retrieved passage's usefulness. Over time this down-weights precedents that keep leading to bad recommendations — the same override-tracking mechanism that feeds 10.1's Autopilot circuit breaker doubles as retrieval quality control.


## Security & scope

Embedded content is scoped by the **same RBAC** that governs the AI's tools — the retrieval layer can't surface anything the agent wouldn't already be permitted to see through a direct tool call. No embedding of raw passenger PII; incident records are embedded at the operational-fact level (what happened operationally), not passenger-identifying detail.


## Failure mode

If the vector store is unreachable, the agent degrades to tool-only reasoning (no retrieved precedent) rather than failing the whole recommendation — RAG is an enhancement to reasoning quality, never a hard dependency for the AI to function at all.

