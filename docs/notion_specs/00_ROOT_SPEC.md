# [Claude] RailConnect — Train Generation & Real-Time Railway Simulation Platform

> 🧭 **What this is.** RailConnect's next major capability: a production-grade **railway simulation ecosystem** that generates future train schedules, inventory, coaches and seats automatically, then runs those trains through a deterministic real-time operations engine, complete with delays, priority, dispatching, conflict resolution, and an AI operations agent that can recommend but never bypass the deterministic rules.



This space extends the existing RailConnect platform (React/React Native, Spring Boot, Spring Cloud, Kafka, PostgreSQL, Redis, Elasticsearch, Kubernetes) without replacing it. It integrates cleanly with the Train Catalog, Booking, Payment, Notification, and Insight services already defined in the core SAD.




## How this documentation is organized

> 📌 Each section below is its own page, click through for the full detail. This landing page is the map, not the territory.


### Foundations

- Executive Summary and Objectives
- Existing RailConnect Architecture (Context)
- Architectural Principle: AI Never Bypasses Determinism

### Simulation A: Train Generation

- Train Generation Engine
- Data Model: Train Master, Templates and Network Graph
- Conflict Detection and Resolution

### Simulation B: Real-Time Operations

- Simulation Clock and Train Lifecycle
- Dispatcher Engine: Priority, Siding, Junctions, Headway
- Delay Simulation and Propagation

### AI Operations Agent

- AI Railway Operations Agent (Spring AI)
- Autopilot vs Manual: Severity-Based Decision Routing
- Semantic Memory and RAG Architecture (Vector DB, Qdrant)

### Platform Plumbing

- Event Architecture (Kafka)
- APIs and Live WebSocket Contracts
- Service Boundary Decision: Where Does This Live?

### Data Platform

- Time-Series Data Architecture (InfluxDB)

### Experience

- Simulation Control Center (UI/UX)

### Delivery

- Security, Observability and Testing
- Implementation Roadmap & LLD (classes, interfaces, pseudocode)
- Architecture Decision Records (ADR-SIM)
- Success Criteria



---

> 💡 Recommended reading order for a first pass: Executive Summary → Determinism Principle → Train Generation Engine → Simulation Clock → AI Agent → Autopilot vs Manual → RAG Architecture (Qdrant) → Control Center UI → Implementation Roadmap & LLD. That covers the objective, the safety principle, how trains get generated, how they run, how AI assists and increasingly acts on its own within guardrails, what the operator sees, and exactly what to build.


### [Child Page] 01 · Executive Summary & Objectives (ID: 3c190ed2-36da-8139-8e02-c3fa07ac0af2)


### [Child Page] 02 · Existing RailConnect Architecture (Context) (ID: 3c190ed2-36da-815c-a386-cfabbe9d6283)


### [Child Page] 03 · Architectural Principle — AI Never Bypasses Determinism (ID: 3c190ed2-36da-81e6-a4ff-ce8c35922886)


### [Child Page] 04 · Train Generation Engine (ID: 3c190ed2-36da-81ba-9213-dae4bd4ca5e4)


### [Child Page] 05 · Data Model — Train Master, Templates & Network Graph (ID: 3c190ed2-36da-81ba-8b89-c79006bee1d5)


### [Child Page] 06 · Conflict Detection & Resolution (ID: 3c190ed2-36da-8166-ace8-ef7b718e48db)


### [Child Page] 07 · Simulation Clock & Train Lifecycle (ID: 3c190ed2-36da-810a-b21a-ef821111f651)


### [Child Page] 08 · Dispatcher Engine — Priority, Siding, Junctions, Headway (ID: 3c190ed2-36da-817e-81b4-fc7c240971f2)


### [Child Page] 09 · Delay Simulation & Propagation (ID: 3c190ed2-36da-81ff-b288-fa85789e02b2)


### [Child Page] 10 · AI Railway Operations Agent (Spring AI) (ID: 3c190ed2-36da-8144-8317-f59aec73a478)

> 🗃️ **Superseded draft pages, kept for provenance.** A separate session independently drafted the same three capabilities below before they were formalized as pages 19, 20, and 21 above. Their content overlaps heavily and isn't linked into the numbered flow — treat 19/20/21 as canonical (21 now specifies **Qdrant**, not pgvector — see that page), these three as archived first drafts.


### [Child Page] 19 · Autopilot vs Manual — Severity-Based Decision Routing (ID: 3c290ed2-36da-816a-99a7-d4c87b94d88d)


### [Child Page] 10.2 · AI Semantic Memory — Vector DB & RAG Architecture (draft) (ID: 3c190ed2-36da-8152-b8c4-c854e77b3f59)


### [Child Page] 21 · Semantic Memory & RAG Architecture (Vector DB, Qdrant) (ID: 3c290ed2-36da-81b7-823a-d89a7cde65b3)


### [Child Page] 11 · Event Architecture (Kafka) (ID: 3c190ed2-36da-8187-a19c-f64ed70bdf65)


### [Child Page] 12 · APIs & Live WebSocket Contracts (ID: 3c190ed2-36da-8125-882d-fb153a179a87)


### [Child Page] 13 · Service Boundary Decision — Where Does This Live? (ID: 3c190ed2-36da-811c-b065-e4d2d5046beb)


### [Child Page] 10.1 · Autopilot vs Manual Mode — Severity-Based Decision Routing (draft) (ID: 3c190ed2-36da-81d2-be44-e3d263a4d3c2)


### [Child Page] 20 · Time-Series Data Architecture (InfluxDB) (ID: 3c290ed2-36da-8165-ac90-f1aa6b88142a)


### [Child Page] 14 · Simulation Control Center (UI/UX) (ID: 3c190ed2-36da-8147-8d65-dffa015d8a14)


### [Child Page] 15 · Security, Observability & Testing (ID: 3c190ed2-36da-818c-b937-f8a2e17df25b)


### [Child Page] 16 · Implementation Roadmap & LLD (ID: 3c190ed2-36da-8123-9b0c-d8b586d2631e)


### [Child Page] 17 · Architecture Decision Records (ADR-SIM) (ID: 3c190ed2-36da-8177-956d-d4870dda1cc9)


### [Child Page] 18 · Success Criteria (ID: 3c190ed2-36da-8193-9298-c6961358f78f)




---


### [Child Page] 11.1 · Time-Series Data — InfluxDB for Operational Telemetry (draft) (ID: 3c190ed2-36da-811e-87df-d1f64cbbf619)


### [Child Page] 22 · High-Level Design — Entire RailConnect System (ID: 3c290ed2-36da-8150-9073-c0f1db876a37)


### [Child Page] 23 · High-Level Design — Simulation Platform (ID: 3c290ed2-36da-81c5-b5d9-cf6c4dfaa3ee)

