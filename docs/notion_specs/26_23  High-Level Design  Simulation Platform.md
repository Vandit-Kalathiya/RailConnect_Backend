# 23 · High-Level Design — Simulation Platform

> 🗺️ Zooms into the single "Railway Operations / Simulation Service" box from 22. This is the container/component-level view — the major internal building blocks and how they connect — one level above the class-level LLD in 16.


## Component view — inside the Simulation Service

```mermaid
flowchart TB
    GW["API Gateway"] --> API["API Layer\n(REST controllers, §G)"]
    FE["Frontend Dashboard\n(14)"] -->|"WebSocket"| WSGW

    subgraph SIMSVC["Railway Operations / Simulation Service"]
        API --> SCHED
        API --> SIMENG
        API --> AIGW

        subgraph SCHED["Scheduling Engine\n(Simulation A — 04, 05, 06, §B)"]
            GEN["Train Generation Job"]
            TT["Timetable Calculator"]
            CONF["Conflict Validator/Resolver"]
            OPT["Optimizer (OR-Tools, Phase 8)"]
        end

        subgraph SIMENG["Simulation Engine\n(Simulation B — 07, 09, §C)"]
            CLK["Simulation Clock"]
            POS["Position Engine"]
            DEL["Delay Engine"]
            SNAP["Snapshot Manager"]
        end

        subgraph DISP["Dispatch Engine\n(08, §D)"]
            PRI["Priority Engine"]
            JUNC["Junction Arbiter"]
            PLAT["Platform Manager"]
            CMDBUS["Command Bus"]
        end

        subgraph AIGW["AI Gateway\n(10, 19, 21, §E)"]
            AGENT["Spring AI Agent\n+ Tool Registry"]
            SEV["Severity Classifier"]
            POL["Autonomy Policy Service"]
            APPR["Approval Workflow"]
            RAG["RAG Retriever /\nIngestion Pipeline"]
        end

        EVTPUB["Event Publisher"]
        WSGW["Live Projection\nWebSocket Gateway"]

        SCHED --> EVTPUB
        SIMENG --> DISP
        DISP --> CMDBUS --> EVTPUB
        AGENT --> SEV --> POL --> APPR
        POL -->|"auto-execute"| CMDBUS
        APPR -->|"human approved"| CMDBUS
        AGENT --> RAG
        SIMENG --> EVTPUB
        EVTPUB --> WSGW
    end

    SCHED --> PG[("PostgreSQL")]
    SIMENG --> PG
    SIMENG --> REDIS[("Redis\nhot runtime state, locks")]
    DISP --> REDIS
    SIMENG -->|"telemetry"| INFLUX[("InfluxDB\n20")]
    RAG --> QDRANT[("Qdrant\n21")]
    EVTPUB -->|"publish"| KAFKA[["Kafka\n11"]]
    KAFKA -->|"consume"| RAG
    KAFKA --> TC["Train Catalog Service\n(seat/inventory sync)"]
    KAFKA --> NOTIF["Notification Service"]
    AGENT -->|"chat/embeddings"| LLM(["LLM Provider"])
    WSGW -->|"live updates"| FE
```


## Why these four subsystems, and not one engine

| **Subsystem** | **Responsibility** | **Cadence** |
| --- | --- | --- |
| Scheduling Engine | Generates future train operations ahead of time (rolling horizon) | Batch/scheduled — runs before trains exist, not on the hot path |
| Simulation Engine | Advances the clock, positions, delays for trains that already exist | Continuous tick loop — the "heartbeat" of the whole service |
| Dispatch Engine | Resolves conflicts the Simulation Engine surfaces each tick | Reactive — fires only when a conflict is detected |
| AI Gateway | Advises and, within guardrails, acts on top of the above | Event-triggered — anomaly-driven, never on the critical tick path |
> ✅ Each subsystem has a different cadence and a different failure mode, which is exactly why 39 (in the original requirements) insisted on not building one giant `SimulationService` — this diagram is that principle drawn out at the component level, one step above the actual classes in 16 §B–§E.


## Data ownership at this zoom level

| **Store** | **Written by** | **Read by** |
| --- | --- | --- |
| PostgreSQL | Scheduling Engine, Simulation Engine (via Command Bus) | API Layer, Dispatch Engine |
| Redis | Simulation Engine, Dispatch Engine | All subsystems needing current hot state; also the ownership lock (16 §F.5) |
| InfluxDB | Simulation Engine (async, off the tick path) | Grafana, historical trend APIs |
| Qdrant | AI Gateway's ingestion pipeline | AI Gateway's retrieval pipeline only — never a source of live operational truth (21) |
| Kafka | Every subsystem via the shared Event Publisher | AI Gateway (ingestion), Train Catalog, Notification, and the WebSocket Gateway |

## Relationship to 22 and 16

This page is the single "Railway Operations / Simulation Service" box in **22**, expanded. Each subsystem box here (Scheduling Engine, Simulation Engine, Dispatch Engine, AI Gateway) corresponds to one lettered section (§B–§E) in **16**'s class-level LLD — if you need the actual class signatures behind any box above, that's where they live.

