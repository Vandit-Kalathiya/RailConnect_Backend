# RailConnect — Simulation Engine & Operational Architecture

## 1. Overview & Core Philosophy

The **Simulation Service** (`port 4008`) is the real-time operational engine of the RailConnect platform. It provides a high-fidelity digital twin of the railway network with the following core architectural guarantees:

1. **Deterministic Safety (AI Never Bypasses Determinism):** All AI/LLM dispatch suggestions are strictly advisory and must pass through the `DeterministicSafetyValidator` to prevent priority inversion, headway violations, or signal conflicts.
2. **Virtual Time Synchronization:** The `SimulationClock` supports acceleration factors from $1.0\times$ (real-time) to $60.0\times$ with pause, resume, and seamless rate scaling.
3. **Physics-Based Position Engine:** Trains do not jump instantaneously between stations; their positions are computed at each 1-second physics tick using trapezoidal speed profiles (15% acceleration, 70% cruise, 15% deceleration) and interpolated GPS coordinates.
4. **Cascading Delay Propagation:** Delays propagate to downstream and follower trains based on block section headway rules and station dwell times.

---

## 2. Train Lifecycle State Machine (17 States)

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED
    SCHEDULED --> PREPARING: T - 30m
    PREPARING --> BOARDING: T - 15m
    BOARDING --> DEPARTED: T = 0
    DEPARTED --> ACCELERATING
    ACCELERATING --> RUNNING
    RUNNING --> DECELERATING: Approaching Station
    DECELERATING --> APPROACHING
    APPROACHING --> ARRIVED
    ARRIVED --> DWELLING: Passengers Board/Alight
    DWELLING --> DEPARTED: Depart Next Station
    
    RUNNING --> HELD: Signal / Contention Hold
    HELD --> RUNNING: Signal Cleared
    
    RUNNING --> DELAYED: Speed Restriction
    DELAYED --> RUNNING
    
    ARRIVED --> TERMINATED: Final Destination Reached
    TERMINATED --> [*]
    
    RUNNING --> CANCELLED: Severe Blockage
    CANCELLED --> [*]
```

---

## 3. High-Performance Subsystems

### 3.1 Rolling Horizon Generation Engine
- Automatically generates daily operational runs for scheduled trains based on day-of-week recurrence.
- Builds deterministic coach layouts and reproducible seat maps using a PRNG seed.
- Resolves conflicting paths using priority ranking (Superfast/Rajdhani > Express > Passenger > Freight).

### 3.2 Dispatch Engine & Command Bus
- Operates on a sealed `Command` bus with optimistic locking.
- Includes `JunctionArbiter` to resolve diamond crossings and track merging points.
- Enforces `HeadwayValidator` (maintains minimum 3-minute safety headway between consecutive trains on the same block section).

### 3.3 Delay Engine & Cascaded Propagation
- Distinguishes between **Primary Delays** (e.g. Signal failure, locomotive fault, track defect) and **Secondary Delays** (knock-on delays suffered by trailing trains).
- Automatically records delay events into `railconnect_simulations.delay_events` and broadcasts real-time alerts.

---

## 4. Multi-Layer Storage & Time-Series Telemetry

1. **PostgreSQL (`railconnect_simulations`):** Relational state, scenarios, generated train runs, schedule stops, dispatch decisions, and delay events.
2. **InfluxDB (`railconnect_telemetry`):** High-frequency physics telemetry metrics (train speed km/h, track coordinates, power consumption, regenerative braking recapture).
3. **Qdrant Vector Database (`operational_memory`):** Semantic vector memory storing historical operational incident resolutions for Retrieval-Augmented Generation (RAG).
