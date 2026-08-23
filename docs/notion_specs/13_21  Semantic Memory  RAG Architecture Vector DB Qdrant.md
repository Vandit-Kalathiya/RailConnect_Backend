# 21 · Semantic Memory & RAG Architecture (Vector DB, Qdrant)

> 🧠 Gives the AI Agent semantic memory: the ability to find *similar past situations* ("has a conflict like this happened at this junction before, and what worked?") rather than only reasoning from live structured state. This complements the tool-calling in 10 — it doesn't replace it.


## This still obeys 03 · AI Never Bypasses Determinism

> 🔒 Retrieved context is **grounding input into the AI's proposal** — nothing more. A retrieved precedent can inform what the AI recommends; it cannot skip Tool Schema Validation, Conflict Detection, Severity Classification (19), or human approval on anything Critical. Treat RAG output with exactly the same suspicion as the AI's own reasoning, because that's what it's feeding.


## What gets embedded

| **Source** | **Example content** |
| --- | --- |
| Closed incident / delay records | AI- or operator-written natural-language summaries of what happened and why ("Junction J-14 conflict, 2026-08-12, resolved by holding Train 22841 for 6 min, no cascade") |
| Past AI recommendations + outcomes | What was proposed, whether it was approved/rejected/overridden, and the eventual result — this is what lets the agent learn from its own track record without retraining the model |
| Operational policies & ADRs | This documentation itself — ADR-SIM records (17), railway rule definitions — so the agent can ground recommendations in documented policy, not just pattern-matching |
| Station / junction operational notes | Known quirks ("Platform 3 at Vadodara routinely runs long dwell on weekday mornings") |

## Vector store decision record — Qdrant (confirmed)

> ✅ **Decision: Qdrant**, a dedicated vector database. This supersedes the earlier "start with pgvector, graduate later" framing — the platform is standardizing on Qdrant directly.

| **Option** | **Verdict** |
| --- | --- |
| **Qdrant (chosen)** | Purpose-built HNSW indexing, strong performance at scale with rich payload/metadata filtering, fully self-hostable, first-class Spring AI `VectorStore` support via `spring-ai-starter-vector-store-qdrant`, and runs alongside the platform's existing containerized infra via `spring-boot-docker-compose`  • `spring-ai-spring-boot-docker-compose` for local dev. |
| pgvector (Postgres extension) | Was the deferred-decision default in the earlier draft of this page. Not used now — avoids splitting vector-index tuning concerns into the same database carrying transactional load. |
| Managed/SaaS vector DBs (Pinecone etc.) | Rejected — external third-party dependency for something fully self-hostable. |

## New Spring AI dependencies this decision brings in

| **Dependency** | **Role here** |
| --- | --- |
| `spring-ai-starter-vector-store-qdrant` | The `VectorStore` binding to Qdrant — the interface the ingestion and retrieval pipelines below write to and query |
| `spring-ai-rag` | Spring AI's retrieval-augmentation module — provides the `RetrievalAugmentationAdvisor` / `QuestionAnswerAdvisor` pattern used below instead of hand-rolled prompt-stuffing |
| `spring-ai-tika-document-reader` | Parses non-database sources (PDFs, Word docs) into ingestible text — how Operational Policies & ADRs and Station/Junction notes get in when they aren't already structured rows |
| `spring-ai-redis-semantic-cache` | Caches semantically-similar AI Agent queries in Redis so a near-duplicate situation skips a full LLM + retrieval round-trip — see 10 · AI Railway Operations Agent |
| `spring-boot-docker-compose`  • `spring-ai-spring-boot-docker-compose` | Local-dev convenience — auto-manages the Qdrant container via `docker-compose.yml` locally; optional at runtime, never used in Kubernetes deployments |
Full dependency block and how each piece fits across the whole LLD is consolidated in **16 · Implementation Roadmap & LLD**.


## Ingestion pipeline

```mermaid
flowchart TD
    K[Kafka: incident closed / AI decision recorded] --> SUM[Spring AI: Summarize into natural language]
    DOC[Operational docs: policies, ADRs, station notes] --> TIKA[spring-ai-tika-document-reader]
    TIKA --> CHUNK
    SUM --> CHUNK[Chunk text]
    CHUNK --> EMB[Embedding Model]
    EMB --> META[Attach payload: trainId, stationId, severity, outcome, RBAC scope]
    META --> STORE[(Qdrant Collection: operational_memory)]
```

New incidents and closed AI decisions are embedded **continuously**, driven by the same Kafka events already flowing through the platform (11) — not a nightly batch. The agent's semantic memory grows as operations happen.


## Retrieval pipeline — how it plugs into the existing AI Agent

```mermaid
sequenceDiagram
    participant Detect as Anomaly Detection
    participant Agent as Spring AI Agent
    participant Emb as Embedding Model
    participant VS as Vector Store
    participant Rules as Deterministic Rules Engine
    participant Sev as Severity Classification (19)

    Detect->>Agent: Anomaly flagged
    Agent->>Emb: Embed the current situation
    Emb->>VS: Similarity search + metadata filter (RBAC scope, resource type)
    VS-->>Agent: Top-K similar past incidents, with outcomes
    Agent->>Agent: Reason over live state + retrieved precedent
    Agent->>Rules: Propose action (grounded, cites precedent)
    Rules->>Sev: Continue through the unchanged validation + severity pipeline
```

This adds one new READ tool to the set in 10: `searchOperationalHistory(query, filters)` — same READ/WRITE separation, same permission model, no new privilege.


## Guardrails specific to RAG

- **RBAC-scoped retrieval**: every embedded chunk carries the permission scope of its source data; a query never returns content the requesting context couldn't otherwise see. This is a metadata filter at query time, not a trust assumption.
- **Mandatory citation**: every AI recommendation that used retrieved context must show the source record IDs in the AI Decision Details UI (14) — no unattributed "I recall that..." claims. If it can't cite a real record, it doesn't get to claim precedent.
- **Freshness SLA**: an incident closed at time T should be searchable within a configured window (e.g. 5 minutes) — tracked as a metric (`rag.ingestion.lag`) alongside the other observability metrics in 15.
- **No silent scope creep**: this is precedent retrieval for railway operations context, not a general-purpose knowledge base — don't let ingestion sources expand without a deliberate decision to add them.

## Data model (Qdrant collection)

```javascript
collection: operational_memory
  vector size: matches embedding model dimension (e.g. 1536)
  distance: Cosine

point
  id (uuid)
  vector (float[])
  payload {
    sourceType   // INCIDENT | AI_DECISION | POLICY | STATION_NOTE
    sourceId     // reference to the originating Postgres/Kafka record
    textChunk
    trainId
    stationId
    sectionId
    severity
    outcome
    rbacScope
    createdAt
  }
```

Payload fields double as Qdrant filter conditions at query time (see 16 · Implementation Roadmap & LLD for the full `VectorStore` wiring and the `QdrantFilterBuilder` used for RBAC-scoped, metadata-filtered retrieval).


## Implementation plan

1. Stand up pgvector as an extension on the existing PostgreSQL instance (or a dedicated schema/database if you want isolation from transactional load) — no new infrastructure to provision.
1. Build the ingestion consumer off existing Kafka topics (11); start with just closed incidents and AI-decision outcomes — the two highest-value sources — before adding policy docs and station notes.
1. Add `searchOperationalHistory()` as a new READ tool in the AI Agent's tool set (10), gated by the same permission model as every other tool.
1. Build the citation requirement into the AI Decision Details UI (14) before this ships — don't let ungrounded claims reach an operator.
1. Instrument `rag.ingestion.lag` and retrieval latency as metrics (15).
1. Wire `spring-ai-redis-semantic-cache` in front of the retrieval + LLM call so repeated near-identical situations (e.g. the same recurring platform-3 dwell pattern) don't re-run the full pipeline every time.
1. See **16 · Implementation Roadmap & LLD** for the concrete class breakdown: `EmbeddingIngestionService`, `OperationalMemoryRetriever`, `QdrantCollectionInitializer`, and how they wire into the AI Agent's `ChatClient` via a `RetrievalAugmentationAdvisor`.
