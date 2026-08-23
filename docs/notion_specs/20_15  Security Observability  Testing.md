# 15 · Security, Observability & Testing


## Security — admin-only surface

Permissions: `SIMULATION_VIEW, SIMULATION_START, SIMULATION_STOP, SIMULATION_GENERATE, TRAIN_HOLD, TRAIN_RELEASE, TRAIN_PRIORITY_CHANGE, SIMULATION_SCENARIO_MANAGE, AI_RECOMMENDATION_APPROVE`. Never exposed to normal customers — this is operator/admin surface only.


## Audit logging

Every train generation, schedule change, delay injection, priority change, hold/release, platform change, simulation change, AI recommendation/action, and admin command is audited with `actor, action, target, beforeState, afterState, timestamp, correlationId, simulationId, reason`.


## Observability

| **Metric family** | **Examples** |
| --- | --- |
| Fleet state | trains.running, trains.delayed, trains.held, trains.completed, trains.cancelled |
| Network | active.conflicts, platform.occupancy, track.occupancy |
| Delay | average.delay, max.delay, delay.propagation |
| Dispatch & AI | dispatch.decisions, ai.recommendations, ai.actions |
| Engine health | simulation.tick.duration, simulation.processing.lag, event.processing.lag, generation.duration |
Grafana dashboards: Simulation Health, Train Operations, Network Congestion, Delay Analytics, AI Operations, Generation Jobs, Kafka Health — extends the existing Observability Service rather than standing up a second monitoring stack.

> ⏱️ **Simulation lag** is the health signal unique to this system: if simulation time is 10:15:00 but the engine has only processed up to 10:14:45, the simulation is falling behind real time. Expose `simulationLag` explicitly and alert on it.


## Failure handling & multi-instance safety

Design for recovery from: engine crash, Kafka outage, Redis outage, DB outage, WebSocket outage, AI provider outage, solver failure, generation job failure, worker failure — **never** creating duplicate train operations after a restart. Only one simulation engine instance should own a given simulation's clock at a time — use leader election / distributed locking to prevent two nodes independently advancing the same clock.


## Concurrency

Race condition example: an admin holds Train B at the same moment the AI releases it. Resolve deterministically with optimistic locking + version numbers + command validation + idempotency — not "last write wins" by accident.


## Testing strategy

Unit · Integration · Contract · Component · Simulation · Property-based · Load · Chaos · End-to-end.

> 🧪 **Property-based testing carries the most weight here.** Generate random railway networks/schedules and verify invariants: a track section never has two incompatible trains · a train is never at two stations at once · arrival never precedes departure · a held train never moves · a completed train never returns to RUNNING · a platform never has incompatible simultaneous operations.


## Performance targets to design against

10,000 trains · 100,000 route segments · 1,000 stations · 50,000 concurrent train state updates. Load profiles: Small (100 trains), Medium (1,000), Large (10,000), Stress (50,000+) — as configuration profiles, not hardcoded scale.

