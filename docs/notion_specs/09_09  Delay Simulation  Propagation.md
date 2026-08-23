# 09 · Delay Simulation & Propagation


## Realistic, not universal, delay

> 🎲 Not every train should be delayed. Use a configurable probability distribution, seeded for reproducibility.

| Delay range | Probability |
| --- | --- |
| 0–2 min | High |
| 3–5 min | Moderate |
| 6–15 min | Low |
| 15+ min | Rare |

## Delay causes modeled

Signal delay · station congestion · passenger boarding delay · track congestion · preceding train · platform unavailability · junction conflict · operational hold · weather simulation · technical issue · crew-related delay · priority train movement.

Each delay record carries: `delayId, trainId, cause, startTime, duration, affectedSection, severity, createdBy, source, confidence`.


## Propagation — the part that makes it feel real

```mermaid
flowchart LR
    A["Train A delayed 8 min"] --> B["Train A occupies track longer"]
    B --> C["Train B cannot enter section"]
    C --> D["Train B delayed 5 min"]
    D --> E["Train C affected at junction"]
```

The system tracks **Primary delay → Secondary delay → Cascading delay** as distinct, traceable links — not just a single "current delay" number per train. This is what makes "why was Train 12951 delayed" answerable, not just "is it delayed."


## End-to-end delay → dashboard sequence

```mermaid
sequenceDiagram
    participant DE as Delay Engine
    participant SS as Simulation State
    participant CD as Conflict Detection
    participant DP as Dispatcher
    participant PE as Priority Evaluation
    participant SD as Siding Decision
    participant K as Kafka
    participant LP as Live Projection
    participant WS as WebSocket
    participant AD as Admin Dashboard

    DE->>SS: Apply delay to Train A
    SS->>CD: Re-evaluate downstream conflicts
    CD->>DP: Conflict detected with Train B
    DP->>PE: Evaluate priority
    PE->>SD: Decide hold vs siding for lower-priority train
    SD->>SS: Update train + track state
    SS->>K: Publish TrainDelayed, TrainHeld events
    K->>LP: Update live projection
    LP->>WS: Push compact state update
    WS->>AD: Dashboard reflects new state in real time
```


## AI's role here

Delay **prediction** (predicted destination delay + confidence, see 10) is advisory input into this pipeline — it never sets `TrainDelayed` directly. Confidence values must be genuinely calculated (e.g. from historical pattern match strength), never fabricated placeholders.

