# 07 · Simulation Clock & Train Lifecycle


## SimulationClock abstraction

> ⛔ Never call `System.currentTimeMillis()` directly throughout the app. Everything reads time through `SimulationClock`.

`getCurrentTime()` · `getSimulationTime()` · `getSpeed()` · `pause()` · `resume()` · `setSpeed()` · `advance()` · `reset()`

Supported speeds: 1x, 1.5x, 2x, 5x, 10x, 30x, 60x, optionally 100x/1000x for dev. **1x must behave like real wall-clock time** — that's the production-like mode.

| **Mode** | **Formula** | **Use case** |
| --- | --- | --- |
| Real-Time | Simulation Time = Wall Clock Time | Production-like behavior; a train scheduled 10:10 that hasn't departed by 10:15 is genuinely 5 min late |
| Accelerated | Simulation Time = Wall Clock Time × Speed Factor | Dev/test/demo — watch a full journey complete in minutes |

## Train lifecycle — explicit state machine, not booleans

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED
    SCHEDULED --> READY
    READY --> BOARDING
    BOARDING --> DEPARTED
    DEPARTED --> RUNNING
    RUNNING --> APPROACHING_STATION
    APPROACHING_STATION --> ARRIVED
    ARRIVED --> DWELLING
    DWELLING --> DEPARTED
    RUNNING --> ARRIVED_DESTINATION
    ARRIVED_DESTINATION --> COMPLETED
    COMPLETED --> [*]
    RUNNING --> DELAYED
    RUNNING --> HELD
    RUNNING --> SIDELINED
    RUNNING --> DIVERTED
    SCHEDULED --> CANCELLED
    RUNNING --> TERMINATED
    RUNNING --> EMERGENCY
```


## Position, speed & dwell simulation

Between stations, the engine tracks distance traveled, percentage complete, estimated position (lat/lon where available), speed, ETA, and remaining distance — using a **simplified speed model** (acceleration / cruising / deceleration / speed restrictions), not full physics. It needs to feel realistic, not be physically perfect.

At each station: **Arrival → Dwell → Departure**. Actual dwell can exceed scheduled dwell (station congestion, passenger volume, operational events) — that difference *is* a delay, tracked explicitly.


## Snapshots for recovery & replay

> 📸 Every ~30 seconds, snapshot: simulationTime, trainStates, trackStates, platformStates, stationStates, activeDelays, activeConflicts. This is what makes recovery, restart, debugging, replay, and "time travel" possible — see 17 for reproducibility guarantees.

