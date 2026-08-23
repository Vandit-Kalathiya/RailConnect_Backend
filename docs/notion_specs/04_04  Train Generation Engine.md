# 04 · Train Generation Engine


## Rolling booking horizon, not a monthly batch

> 📅 Configurable **TODAY + N DAYS** window (e.g. `generation.horizon.days=30`). Every day, the job ensures required train operations exist out to that horizon. Idempotent — running it twice must never duplicate a train.


## Generation job flow

```mermaid
flowchart TD
    A[Feature Flag ON] --> B[Scheduler]
    B --> C[Determine Required Booking Horizon]
    C --> D[Load Train Templates]
    D --> E[Load Railway Network]
    E --> F[Generate Candidate Operations]
    F --> G[Generate Routes]
    G --> H[Generate Timetable]
    H --> I[Generate Coach Composition]
    I --> J[Generate Seats]
    J --> K[Validate Constraints]
    K --> L[Detect Conflicts]
    L --> M[Resolve Conflicts]
    M --> N[Persist Valid Operations]
    N --> O[Generate Daily Inventory]
    O --> P[Publish Events]
    P --> Q[Update Search Index]
    Q --> R[Update Simulation State]
```

The job supports retry, restart, resume, partial failure recovery, metrics, audit history, dry-run, preview, and rollback where appropriate.


## Spring Batch — use it where it earns its place

> ⚖️ Spring Batch adds real value here because of **restartability** and **partitioned/parallel processing** for large generation runs. Don't reach for it just because it's available — for a small nightly job, a simpler scheduled task may be sufficient. Classify per environment: REQUIRED for high-volume production generation, OPTIONAL for a small dev/demo dataset.


## Train Templates — don't invent coach configs on the fly

Configurable templates (Rajdhani, Shatabdi, Superfast, Express, Regional, Intercity, Passenger) each define typical coach composition, coach types, seat/berth layout, average/max speed, typical halt duration, priority, and operating pattern. The generator introduces **controlled** variation on top of a template — never fully random composition.


## Coach & seat generation

Composition is a function of **Train Type + Template + Route + Expected Demand + Operational Constraints** — not a hard-coded formula. Seat generation is **deterministic**: regenerating a coach configuration must yield the same seat layout every time.

| **Class** | **Berth/Seat types** |
| --- | --- |
| AC 1 Tier | Cabin / Coupe, Berths |
| AC 2 Tier | Lower, Upper, Side Lower, Side Upper |
| Sleeper | Lower, Middle, Upper, Side Lower, Side Upper |
| Chair Car | Numbered seats |
| General | Capacity model appropriate to class |

## Deterministic randomness

> 🎲 `simulationSeed = 20260819` — same seed + network + templates + configuration always reproduces the same dataset. Critical for testing, debugging, bug reproduction, performance testing, and demos.


## Feature flag & configuration

`simulation.train-generation.enabled` supports ON / OFF / DRY_RUN. Paired config: `generation.horizon.days`, `generation.batch.size`, `generation.max.trains.per.route`, `generation.seed`, `generation.conflict.strategy`. Feature flag changes are audited.

