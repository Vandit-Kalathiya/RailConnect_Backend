# 08 · Dispatcher Engine — Priority, Siding, Junctions, Headway

> 🧠 The Train Dispatcher / Operations Engine is the operational brain: it monitors train, track, station and platform state, detects conflicts, evaluates priority, resolves conflicts, holds/releases trains, assigns platforms, manages junctions, propagates delays, and publishes every decision as an event.


## Simulation engine internals — not one giant service

```javascript
Simulation Engine
├── Clock
├── State Manager
├── Train Runtime Manager
├── Position Engine
├── Delay Engine
├── Conflict Engine
├── Dispatcher
├── Platform Manager
├── Track Manager
├── Station Manager
├── Event Publisher
└── Snapshot Manager
```


## Priority → hold/siding decision

Dynamic priority (e.g. Train A = 10, Train B = 5). If both need the same track, the higher-priority train proceeds; the lower-priority train may wait, slow down, hold at station, use a siding, change platform, or take an alternate path. The engine's decision must be **deterministic** — same inputs, same outcome, every time.


## Junction conflicts

Two trains routed through the same junction from different tracks cannot occupy it simultaneously. The dispatcher determines priority, reserves the junction, allows the first train through, holds the second, then releases and resumes it.


## Track occupancy states

```mermaid
stateDiagram-v2
    [*] --> FREE
    FREE --> RESERVED
    RESERVED --> OCCUPIED
    OCCUPIED --> RELEASED
    RELEASED --> FREE
    FREE --> MAINTENANCE
    MAINTENANCE --> FREE
```

No two incompatible trains may occupy the same protected section, ever.


## Headway management

Minimum separation between trains on the same section, configurable by track type, direction, signal model, train type, and section — e.g. Train A leaves a section at 10:10, Train B cannot enter before 10:12 unless configured railway rules allow otherwise.


## Command model

All state-changing operations go through explicit commands — `StartSimulation`, `PauseSimulation`, `ResumeSimulation`, `ResetSimulation`, `GenerateTrains`, `InjectDelay`, `HoldTrain`, `ReleaseTrain`, `ChangePriority`, `AssignPlatform`, `ResolveConflict` — each passing through Authorization → Validation → Rules → Execution.

