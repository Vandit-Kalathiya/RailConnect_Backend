# 20 · Time-Series Data Architecture (InfluxDB)

> 📈 InfluxDB is already provisioned in the platform's infrastructure (Observability stack). This extends that existing instance for simulation telemetry rather than standing up new infra.


## The three-way data split

| **Store** | **Holds** | **Why** |
| --- | --- | --- |
| **PostgreSQL** | Train Master, TrainOperation, discrete entities, transactional/audit records | Source of truth for anything with strong consistency needs and low write volume relative to telemetry |
| **Redis** | Current/hot state only — last-known train position, active track/platform occupancy, active clock | Fast point lookups for "what's true right now"; never a history |
| **InfluxDB (new)** | Continuous, high-frequency, timestamped telemetry — the history Redis doesn't keep | Purpose-built for exactly this write pattern at this volume; PostgreSQL alone would strain under 10,000 trains reporting position every few seconds |

## What goes into InfluxDB

| **Measurement** | **Tags** (indexed) | **Fields** (values) |
| --- | --- | --- |
| `train_position` | trainNumber, simulationId, status | lat, lon, speedKmh, percentComplete, delayMinutes |
| `train_delay` | trainNumber, cause, severity | delayMinutes, cascadeCount |
| `track_occupancy` | trackSectionId, occupancyState | durationSeconds |
| `platform_occupancy` | stationId, platformId | durationSeconds |
| `simulation_engine_health` | simulationId | tickDurationMs, simulationLagMs, eventProcessingLagMs |
| `ai_decision_metrics` | mode, severity, autoExecuted | decisionLatencyMs, count |

## Write path — never blocks the simulation tick

```mermaid
flowchart LR
    ENGINE[Simulation Engine] --> K[Kafka: train.position.events, etc.]
    K --> W[InfluxDB Writer Consumer]
    W -->|batched, async| IDB[(InfluxDB)]
```

> ⚡ The engine publishes to Kafka and moves on — it never waits on an InfluxDB write. A dedicated consumer batches and writes asynchronously. If InfluxDB is briefly unavailable, the simulation keeps running; telemetry history has a gap, operational state does not.


## Read path

Grafana queries InfluxDB directly as a native datasource for the Simulation Health, Network Congestion, and Delay Analytics dashboards (15). The frontend's Train Timeline and live-map "trail" (14) read through a thin API in the Railway Operations Service that wraps range queries — the frontend never queries InfluxDB directly.


## Retention & downsampling

| **Resolution** | **Retention** |
| --- | --- |
| Raw (per-tick) | 7 days — enough for recent-incident replay and debugging |
| Downsampled (1-minute rollups) | 90 days — trend analysis, delay-pattern history feeding the RAG pipeline (see 21) |
| Downsampled (1-hour rollups) | 2 years — long-range congestion/seasonality analysis |
Downsampling runs as scheduled InfluxDB tasks (continuous queries), not application code — keep this logic in the database where it belongs.


## Decision record: why InfluxDB over TimescaleDB or plain partitioned PostgreSQL

| **Option** | **Verdict** |
| --- | --- |
| PostgreSQL + partitioned tables | Works at small scale; degrades under high-cardinality, high-frequency writes at the 10,000-train target scale. Adds operational complexity to a database that's also carrying transactional load. |
| TimescaleDB | A reasonable alternative — gets you time-series performance while staying in the Postgres ecosystem. Rejected mainly because InfluxDB is **already deployed** in this platform's Observability stack; adding TimescaleDB would mean running two time-series systems for one job. |
| **InfluxDB (chosen)** | Purpose-built for this write pattern, already provisioned, already a native Grafana datasource. **Classification: RECOMMENDED now, REQUIRED at the 10,000-train / Stress load profile** (see 15). |

## Implementation plan

1. Confirm the existing InfluxDB instance's bucket/org/retention config can host a new `simulation` bucket alongside its current usage — don't share retention policy with unrelated data.
1. Define the measurement schema above; build the Kafka-consuming writer as its own small, horizontally-scalable component (not embedded inside the simulation engine).
1. Wire Grafana to the new bucket; build the Simulation Health, Network Congestion, and Delay Analytics dashboards (15) against it.
1. Add the downsampling tasks and confirm retention actually prunes raw data on schedule — test this before trusting it in a long-running environment.
1. Wire the Train Timeline / live-map trail API in the Railway Operations Service to read from InfluxDB range queries.
