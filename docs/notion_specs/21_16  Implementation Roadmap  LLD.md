# 16 · Implementation Roadmap & LLD

> 🧭 Build foundations before intelligence. Phases 1–6 (deterministic engine) come before Phase 7 (AI) — there is nothing for the AI to advise on until the simulation itself is trustworthy. This page is both the phased roadmap **and** the LLD: every class below is scoped to a phase, so "what do I build next" and "what does it look like inside" live in one place.


## Phased roadmap

| **Phase** | **Delivers** | **LLD section** |
| --- | --- | --- |
| 1 | Domain model: railway network, train templates, train master, train operation, coach/seat model | §A |
| 2 | Train generation engine: timetable generation, conflict detection, generation jobs | §B |
| 3 | Simulation clock, train runtime state, track occupancy, station operations, platform allocation | §C |
| 4 | Delay engine, priority engine, dispatcher, conflict resolution, siding simulation | §D |
| 5 | Kafka events, live projection, WebSocket, live dashboard | §F |
| 6 | Simulation scenarios, snapshots, replay, deterministic seeds | §C.7 |
| 7 | Spring AI: severity/autonomy, tool calling, RAG on Qdrant, cold-start seeding, AI audit | §E |
| 8 | Optimization, advanced conflict resolution, predictive delay, network-wide optimization | §B.6 |
| 9 | Performance, load testing, chaos testing, Kubernetes, observability hardening | §F, 15 |

## Maven dependencies

> 📦 Core Spring Boot/Cloud/Kafka/Redis/Postgres dependencies are unchanged from the base RailConnect stack. Listed below are the dependencies **specific to this simulation platform** — including the six confirmed for AI/RAG/local-dev.

```xml
<!-- Core reactive/web + persistence (as in the base platform) -->
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-redis</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-websocket</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
<dependency><groupId>org.springframework.kafka</groupId><artifactId>spring-kafka</artifactId></dependency>
<dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>

<!-- Simulation-specific: scheduling / optimization -->
<dependency><groupId>com.google.ortools</groupId><artifactId>ortools-java</artifactId></dependency>

<!-- Time-series (20) -->
<dependency><groupId>com.influxdb</groupId><artifactId>influxdb-client-java</artifactId></dependency>

<!-- Spring AI core + chosen model provider -->
<dependency><groupId>org.springframework.ai</groupId><artifactId>spring-ai-starter-model-openai</artifactId></dependency>

<!-- Confirmed for RAG / Qdrant / semantic cache / local dev (21) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-docker-compose</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-spring-boot-docker-compose</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-redis-semantic-cache</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-rag</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-vector-store-qdrant</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-tika-document-reader</artifactId>
</dependency>

<!-- Testing -->
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>kafka</artifactId><scope>test</scope></dependency>
<dependency><groupId>net.jqwik</groupId><artifactId>jqwik</artifactId><scope>test</scope></dependency>
```

> 💡 `spring-boot-docker-compose` + `spring-ai-spring-boot-docker-compose` are `optional`/`runtime`-only: they auto-start a local `docker-compose.yml` (Postgres, Redis, Kafka, Qdrant, InfluxDB) when you run the app locally, and are simply absent from the production artifact's active behavior — Kubernetes owns container lifecycle there (15/16 §F.5).


## Project structure

```javascript
simulation-service/
├── api/                    § G — REST controllers, DTOs
├── domain/                 § A — pure business rules, no framework leakage
│   ├── train/
│   ├── station/
│   ├── track/
│   ├── platform/
│   └── network/
├── scheduling/              § B — Simulation A (generation-time)
│   ├── generator/
│   ├── template/
│   ├── timetable/
│   ├── validator/
│   ├── optimizer/
│   └── conflict/
├── simulation/               § C — Simulation B (the ticking engine)
│   ├── clock/
│   ├── engine/
│   ├── state/
│   ├── delay/
│   ├── position/
│   └── snapshot/
├── dispatch/                 § D — real-time operational brain
│   ├── rules/
│   ├── priority/
│   └── actions/
├── ai/                       § E — advisory only, calls dispatch/scheduling through the same validated command path as everything else
│   ├── agent/
│   ├── tools/
│   ├── policy/
│   ├── rag/
│   └── audit/
├── infrastructure/            § F
│   ├── persistence/
│   ├── kafka/
│   ├── redis/
│   ├── influx/
│   ├── websocket/
│   └── vectorstore/
└── config/                    § H
```


## Configuration surface (centralized, never hardcoded)

`simulation.clock.mode` · `simulation.clock.speed` · `simulation.tick.interval` · `simulation.generation.enabled` · `simulation.generation.horizon` · `simulation.delay.enabled` · `simulation.delay.distribution` · `simulation.dispatch.enabled` · `simulation.ai.enabled` · `simulation.ai.mode` (`MANUAL`/`AUTOPILOT`, 19) · `simulation.ai.emergency-pause` (10) · `simulation.ai.severity.thresholds.*` · `simulation.conflict.strategy` · `simulation.rag.qdrant.collection` · `simulation.rag.cold-start.enabled` (§E.6) · `simulation.influx.bucket` (20)


---


# § A — Domain Model (Phase 1)

> 📐 Pure Java/Kotlin objects, JPA-annotated, zero framework logic beyond persistence mapping. Everything else in the system depends on these; these depend on nothing else in the app.

```java
// domain/train/Train.java — the logical train (master), per 05
@Entity
class Train {
    TrainId id;
    String trainNumber;          // e.g. "12951"
    String name;                 // "Mumbai Rajdhani"
    TrainType type;               // RAJDHANI, SHATABDI, SUPERFAST, EXPRESS, REGIONAL, INTERCITY, PASSENGER
    TemplateId templateId;        // FK -> TrainTemplate
    StationId sourceStationId;
    StationId destinationStationId;
    RouteId routeId;
    Set<DayOfWeek> runningDays;
    int priority;                 // 1 (highest) .. 6, see 06
    boolean active;
}

// domain/train/TrainTemplate.java — per 08
@Entity
class TrainTemplate {
    TemplateId id;
    String name;                  // "Rajdhani Template"
    CoachCompositionRule coachCompositionRule;   // see B.4
    double avgSpeedKmh;
    double maxSpeedKmh;
    Duration typicalHaltDuration;
    int defaultPriority;
    OperatingPattern operatingPattern;
}

// domain/train/TrainOperation.java — one simulated journey, per 05
@Entity
class TrainOperation {
    TrainOperationId id;
    TrainId trainId;
    LocalDate journeyDate;
    SimulationId simulationId;
    TrainLifecycleState state;    // see C.2 state machine
    int currentPriority;          // may diverge from Train.priority at runtime (08)
    Instant actualDepartureTime;
    Instant actualArrivalTime;
    long version;                 // optimistic locking, see D.5 concurrency

    // behavior — the aggregate root enforces its own invariants
    void transitionTo(TrainLifecycleState next) {
        if (!state.canTransitionTo(next)) throw new IllegalStateTransitionException(state, next);
        state = next;
    }
}

// domain/train/TrainLifecycleState.java — enum-driven state machine, per 07
enum TrainLifecycleState {
    SCHEDULED, READY, BOARDING, DEPARTED, RUNNING, APPROACHING_STATION,
    ARRIVED, DWELLING, ARRIVED_DESTINATION, COMPLETED,
    DELAYED, HELD, SIDELINED, DIVERTED, CANCELLED, TERMINATED, EMERGENCY;

    boolean canTransitionTo(TrainLifecycleState next) {
        return TRANSITION_TABLE.get(this).contains(next); // static adjacency map, unit-tested exhaustively (15 §property-based)
    }
}

// domain/network/Station.java, Junction.java, Platform.java
@Entity class Station { StationId id; String code; String name; List<PlatformId> platformIds; }
@Entity class Platform { PlatformId id; StationId stationId; String label; int capacity; }
@Entity class Junction { JunctionId id; String name; Set<TrackSectionId> connectedSections; }

// domain/network/TrackSection.java — an edge in the railway graph, per 12
@Entity
class TrackSection {
    TrackSectionId id;
    StationId fromStationId;
    StationId toStationId;
    double distanceKm;
    Duration minHeadway;
    double maxSpeedKmh;
    TrackType trackType;          // SINGLE, DOUBLE, ELECTRIFIED, ...
    Direction direction;
    int capacity;
}

// domain/network/RailwayNetworkGraph.java — in-memory graph built from Station/Junction/TrackSection
class RailwayNetworkGraph {
    Map<StationId, List<TrackSectionId>> adjacency;

    List<TrackSectionId> shortestPath(StationId from, StationId to) { /* Dijkstra over distanceKm */ }
    boolean isValidRoute(List<StationId> stops) { /* every consecutive pair has a TrackSection */ }
}

// domain/train/Coach.java, Seat.java — per 10
@Entity class Coach { CoachId id; TrainOperationId trainOperationId; CoachType type; int sequenceNumber; int capacity; }
@Entity class Seat { SeatId id; CoachId coachId; String seatNumber; BerthType berthType; SeatStatus status; }
```


---


# § B — Scheduling / Generation Engine (Phase 2)

> 🛤️ Simulation A. Runs as a scheduled, idempotent job (Spring Batch where restartability/partitioning earns it — see B.7). Never called from the hot request path.


## B.1 Orchestrator

```java
// scheduling/generator/TrainGenerationJob.java
@Component
class TrainGenerationJob {
    GenerationHorizonCalculator horizonCalculator;
    TemplateRepository templateRepository;
    RailwayNetworkGraph network;
    RouteGenerator routeGenerator;
    TimetableCalculator timetableCalculator;
    CoachComposer coachComposer;
    SeatGenerator seatGenerator;
    ConflictValidator conflictValidator;
    ConflictResolver conflictResolver;
    GenerationRunRepository runRepository;
    TrainOperationRepository operationRepository;
    KafkaEventPublisher eventPublisher;

    @Scheduled(cron = "${simulation.generation.cron}")
    GenerationRun run(GenerationMode mode /* ON, DRY_RUN */) {
        GenerationRun genRun = GenerationRun.start(mode, seed = config.seed);
        DateRange horizon = horizonCalculator.requiredHorizon(today(), config.horizonDays);
        // idempotency: only generate operations that don't already exist for (trainId, journeyDate, simulationId)
        List<CandidateOperation> candidates = buildCandidates(horizon);
        for (CandidateOperation c : candidates) {
            if (operationRepository.existsFor(c.trainId(), c.journeyDate())) continue; // idempotent skip
            try {
                Route route = routeGenerator.resolve(c);
                Timetable timetable = timetableCalculator.calculate(route, c.template());
                List<Coach> coaches = coachComposer.compose(c.train(), c.template(), route);
                List<Seat> seats = seatGenerator.generateDeterministic(coaches, seed = config.seed);

                List<Conflict> conflicts = conflictValidator.validate(c, timetable, route);
                if (!conflicts.isEmpty()) {
                    ResolutionResult resolved = conflictResolver.resolve(c, timetable, conflicts);
                    if (resolved.rejected()) { genRun.recordRejected(c, resolved.reason()); continue; }
                    timetable = resolved.timetable();
                }
                if (mode == DRY_RUN) { genRun.recordPreview(c, timetable, coaches); continue; }

                TrainOperation op = persistAll(c, route, timetable, coaches, seats);
                eventPublisher.publish(new TrainScheduled(op));
                genRun.recordGenerated(op);
            } catch (GenerationException e) { genRun.recordFailed(c, e); }
        }
        runRepository.save(genRun.complete());
        return genRun;
    }
}
```


## B.2 Route & timetable

```java
// scheduling/timetable/TimetableCalculator.java
@Component
class TimetableCalculator {
    Timetable calculate(Route route, TrainTemplate template) {
        List<ScheduleStop> stops = new ArrayList<>();
        Instant t = route.baseDepartureTime();
        for (Leg leg : route.legs()) {                    // leg = one TrackSection hop
            Duration travel = travelTime(leg.distanceKm(), template.avgSpeedKmh(), leg.maxSpeedKmh());
            t = t.plus(travel);
            Duration dwell = leg.isTerminus() ? Duration.ZERO : template.typicalHaltDuration();
            stops.add(new ScheduleStop(leg.toStation(), arrival = t, departure = t.plus(dwell)));
            t = t.plus(dwell).plus(config.operationalBuffer());
        }
        return new Timetable(stops);
    }

    private Duration travelTime(double distanceKm, double avgSpeed, double sectionMaxSpeed) {
        double effectiveSpeed = Math.min(avgSpeed, sectionMaxSpeed);
        return Duration.ofMinutes((long)(distanceKm / effectiveSpeed * 60));
    }
}
```


## B.3 Conflict detection

```java
// scheduling/conflict/ConflictValidator.java
@Component
class ConflictValidator {
    List<Conflict> validate(CandidateOperation candidate, Timetable timetable, Route route) {
        List<Conflict> found = new ArrayList<>();
        found.addAll(checkTrackSectionOverlap(timetable, route));   // same section, overlapping interval
        found.addAll(checkPlatformOverlap(timetable));               // same platform, overlapping arrival/departure
        found.addAll(checkHeadway(timetable, route));                // min separation on shared sections
        found.addAll(checkJunctionOverlap(timetable, route));
        found.addAll(checkRollingStockReuse(candidate));              // same physical rake double-booked
        return found;
        // Note: the authoritative guard is the DB exclusion constraint (see F.1) — this validator
        // exists to fail fast and produce a *readable* conflict, not as the sole line of defense.
    }
}
```

```sql
-- infrastructure/persistence/migration — PostgreSQL EXCLUDE constraint, the real backstop
ALTER TABLE track_section_occupancy ADD CONSTRAINT no_overlapping_occupancy
  EXCLUDE USING gist (
    track_section_id WITH =,
    tstzrange(occupied_from, occupied_to) WITH &&
  );
```


## B.4 Coach & seat generation (deterministic)

```java
// scheduling/template/CoachComposer.java
@Component
class CoachComposer {
    List<Coach> compose(Train train, TrainTemplate template, Route route) {
        CoachCompositionRule rule = template.coachCompositionRule();
        int demandFactor = demandEstimator.estimate(route);          // input, not a random roll
        return rule.apply(train.type(), route.characteristics(), demandFactor);
        // rule.apply is pure: same (type, characteristics, demandFactor) -> same composition, always
    }
}

// scheduling/generator/SeatGenerator.java
@Component
class SeatGenerator {
    List<Seat> generateDeterministic(List<Coach> coaches, long seed) {
        List<Seat> seats = new ArrayList<>();
        for (Coach c : coaches) {
            Random rng = new Random(seed ^ c.id().hashCode());       // deterministic per-coach, reproducible
            BerthLayout layout = BerthLayout.forCoachType(c.type()); // fixed layout table, e.g. §10 in the requirements doc
            seats.addAll(layout.instantiate(c.id(), rng));
        }
        return seats;
        // Regenerating the same coach ID with the same seed always yields the same seat layout (per 08 requirement).
    }
}
```


## B.5 Conflict resolution (priority-ordered, never a silent delete)

```java
// scheduling/conflict/ConflictResolver.java
@Component
class ConflictResolver {
    ResolutionResult resolve(CandidateOperation c, Timetable timetable, List<Conflict> conflicts) {
        for (ResolutionStrategy strategy : List.of(
                new ShiftDeparture(), new ShiftArrival(), new ChangePlatform(),
                new ChangeRoute(), new ChangeHaltDuration(), new ChangePriority(),
                new UseAlternateTrack(), new UseSiding())) {
            Optional<Timetable> candidate = strategy.attempt(timetable, conflicts, c.priority());
            if (candidate.isPresent() && conflictValidator.validate(c, candidate.get(), c.route()).isEmpty()) {
                return ResolutionResult.resolved(candidate.get(), strategy.name());
            }
        }
        return ResolutionResult.rejected("No viable resolution within configured strategies");
    }
}
```


## B.6 Optimization boundary (Phase 8, OR-Tools)

```java
// scheduling/optimizer/TimetableOptimizer.java — kept architecturally separate from execution
interface TimetableOptimizer {
    OptimizedSchedule optimize(List<CandidateOperation> candidates, RailwayNetworkGraph network);
}
@Component
class CpSatTimetableOptimizer implements TimetableOptimizer {
    // Wraps Google OR-Tools CP-SAT: variables = start times per operation per section,
    // constraints = headway/platform/junction non-overlap, objective = minimize total shift from ideal schedule.
    // Used only for large batch generation where multiple valid solutions exist and the *best* one matters (06) —
    // NOT used for real-time dispatch decisions (that's § D, which must respond in milliseconds, not solve an ILP).
}
```


## B.7 Spring Batch — where it's justified, not just used

```java
// scheduling/generator/GenerationBatchConfig.java
@Configuration
class GenerationBatchConfig {
    @Bean
    Job trainGenerationBatchJob(JobRepository repo, Step generateStep) {
        return new JobBuilder("trainGeneration", repo).start(generateStep).build();
        // Justified here specifically: partitioned Step per route lets 10,000-train-scale
        // generation runs (§83 in the requirements doc) parallelize and restart from the last
        // committed chunk after a failure, instead of re-running the whole job from zero.
        // For a small dev/demo dataset, TrainGenerationJob above (plain @Scheduled) is sufficient —
        // don't wire Spring Batch until the horizon/train-count actually needs restartability.
    }
}
```


---


# § C — Simulation Engine Core (Phases 3, 6)

> ⏱️ Simulation B. One ticking engine per active simulation. Internally composed of focused single-responsibility components (07/08) — never one giant `SimulationService`.


## C.1 Clock

```java
// simulation/clock/SimulationClock.java
interface SimulationClock {
    Instant getSimulationTime();
    double getSpeed();                 // 1x .. 60x, see 07
    ClockMode getMode();               // REAL_TIME, ACCELERATED
    void pause();
    void resume();
    void setSpeed(double factor);
    void advance(Duration by);         // used by ACCELERATED mode's internal ticker
    void reset(Instant to);
}

@Component
class DefaultSimulationClock implements SimulationClock {
    volatile Instant simulationTime;
    volatile double speed = 1.0;
    volatile boolean paused;
    Instant wallClockAnchor;
    Instant simulationAnchor;

    public Instant getSimulationTime() {
        if (paused) return simulationTime;
        Duration elapsedWall = Duration.between(wallClockAnchor, Instant.now());
        return simulationAnchor.plus(elapsedWall.multipliedBy((long)speed)); // REAL_TIME: speed=1.0 behaves as true wall-clock
    }
}
```


## C.2 Engine orchestration & tick loop

```java
// simulation/engine/SimulationEngine.java
@Component
class SimulationEngine {
    SimulationClock clock;
    TrainRuntimeManager trainRuntimeManager;
    PositionEngine positionEngine;
    DelayEngine delayEngine;
    ConflictEngine conflictEngine;
    Dispatcher dispatcher;               // § D
    SnapshotManager snapshotManager;
    EventPublisher eventPublisher;

    @Scheduled(fixedDelayString = "${simulation.tick.interval}")
    void tick() {
        Instant now = clock.getSimulationTime();
        long tickStart = System.nanoTime();

        for (TrainOperation op : trainRuntimeManager.activeOperations()) {
            positionEngine.advance(op, now);              // C.4
            if (positionEngine.hasArrivedAtNextStation(op)) {
                stationArrivalSequence(op, now);            // C.5 dwell simulation
            }
        }
        List<Conflict> conflicts = conflictEngine.detectActive(now);   // C.6
        dispatcher.resolve(conflicts, now);                              // § D

        if (shouldSnapshot(now)) snapshotManager.capture(currentState()); // C.7

        recordEngineHealth(tickStart, now);                // simulationLagMs metric, see 15
    }
}
```


## C.3 Train runtime state

```java
// simulation/state/TrainRuntimeManager.java
@Component
class TrainRuntimeManager {
    Map<TrainOperationId, TrainRuntimeState> activeState; // Redis-backed (20), hot lookup

    TrainRuntimeState get(TrainOperationId id) { return activeState.get(id); }
    void transition(TrainOperationId id, TrainLifecycleState next) {
        TrainRuntimeState s = activeState.get(id);
        s.trainOperation().transitionTo(next);              // domain invariant enforced here (§A)
        activeState.put(id, s);
        eventPublisher.publish(lifecycleEventFor(next, id)); // TrainDeparted, TrainArrived, ... (11)
    }
}

// simulation/state/TrainRuntimeState.java — the mutable runtime projection, distinct from the persisted TrainOperation
class TrainRuntimeState {
    TrainOperation trainOperation;
    TrackSectionId currentSection;
    double percentThroughSection;
    double currentSpeedKmh;
    int delayMinutes;
    PlatformId currentPlatform;
    int currentPriority;
}
```


## C.4 Position & speed model

```java
// simulation/position/PositionEngine.java
@Component
class PositionEngine {
    void advance(TrainOperation op, Instant now) {
        TrainRuntimeState state = runtimeManager.get(op.id());
        TrackSection section = state.currentSection();
        SpeedProfile profile = speedProfileFor(op, section);   // accel / cruise / decel phases

        double elapsedSeconds = Duration.between(state.lastTickTime(), now).toSeconds();
        double newSpeed = profile.speedAt(state.percentThroughSection());
        double distanceCovered = newSpeed * elapsedSeconds / 3600.0; // km
        double newPercent = state.percentThroughSection() + (distanceCovered / section.distanceKm());

        state.update(currentSpeedKmh = newSpeed, percentThroughSection = clamp(newPercent, 0, 1));
        telemetryWriter.writePosition(op, state, now);          // dual-write to InfluxDB, § F.3 / 20
    }

    boolean hasArrivedAtNextStation(TrainOperation op) {
        return runtimeManager.get(op.id()).percentThroughSection() >= 1.0;
    }
}

// simulation/position/SpeedProfile.java
class SpeedProfile {
    double accelZoneFraction = 0.15, decelZoneFraction = 0.15;
    double maxSpeedKmh;

    double speedAt(double percentThroughSection) {
        if (percentThroughSection < accelZoneFraction) return maxSpeedKmh * (percentThroughSection / accelZoneFraction);
        if (percentThroughSection > 1 - decelZoneFraction) return maxSpeedKmh * ((1 - percentThroughSection) / decelZoneFraction);
        return maxSpeedKmh; // cruising
    }
}
```


## C.5 Station dwell simulation

```java
// simulation/engine/SimulationEngine.java (continued)
void stationArrivalSequence(TrainOperation op, Instant now) {
    trainRuntimeManager.transition(op.id(), ARRIVED);
    Platform platform = platformManager.assign(op, now);          // § D.4 if contested
    trainRuntimeManager.transition(op.id(), DWELLING);

    Duration scheduledDwell = op.timetable().dwellAt(op.currentStation());
    Duration actualDwell = delayEngine.actualDwell(op, scheduledDwell, now); // may exceed scheduled — that excess IS a delay (09)
    scheduleDeparture(op, now.plus(actualDwell));
}
```


## C.6 Delay engine

```java
// simulation/delay/DelayEngine.java
@Component
class DelayEngine {
    DelayDistribution distribution; // configurable, seeded (09)

    Duration actualDwell(TrainOperation op, Duration scheduled, Instant now) {
        DelaySample sample = distribution.sample(seedFor(op, now)); // reproducible given the same seed
        if (sample.minutes() == 0) return scheduled;
        DelayEvent event = new DelayEvent(op.id(), sample.cause(), now, sample.minutes(), currentSection(op), sample.severity());
        delayRepository.save(event);
        propagate(event); // C.6.1
        eventPublisher.publish(new TrainDelayed(op.id(), sample.minutes(), sample.cause()));
        return scheduled.plus(Duration.ofMinutes(sample.minutes()));
    }

    // C.6.1 — propagation: primary -> secondary -> cascading, per 09
    void propagate(DelayEvent primary) {
        List<TrainOperation> downstream = conflictEngine.trainsSharingUpcomingResource(primary.affectedSection());
        for (TrainOperation other : downstream) {
            int inheritedDelay = estimateInheritedDelay(primary, other);
            if (inheritedDelay > 0) {
                DelayEvent secondary = DelayEvent.causedBy(primary, other.id(), inheritedDelay);
                delayRepository.save(secondary);
                eventPublisher.publish(new TrainDelayed(other.id(), inheritedDelay, "CASCADED:" + primary.id()));
                // recursion is bounded by a max-hop config to avoid unbounded cascades in dense networks
            }
        }
    }
}
```


## C.7 Snapshots & replay

```java
// simulation/snapshot/SnapshotManager.java
@Component
class SnapshotManager {
    @Scheduled(fixedRateString = "${simulation.snapshot.interval:30s}")
    void capture(SimulationId id) {
        SimulationSnapshot snap = new SimulationSnapshot(
            id, clock.getSimulationTime(),
            trainRuntimeManager.allStates(), trackManager.allOccupancy(),
            platformManager.allOccupancy(), stationManager.allState(),
            delayRepository.activeDelays(id), conflictEngine.activeConflicts(id)
        );
        snapshotRepository.save(snap);
    }

    ReplaySession replayFrom(SimulationId id, Instant fromTime) {
        SimulationSnapshot base = snapshotRepository.nearestBefore(id, fromTime);
        List<DomainEvent> eventsSince = eventStore.since(id, base.capturedAt());
        return new ReplaySession(base, eventsSince); // caller steps through eventsSince to reconstruct state at any point
    }
}
```


---


# § D — Dispatch Engine (Phase 4)

> 🚦 The real-time operational brain (08). Every state-changing operation is an explicit `Command`, never a direct field mutation from outside this package.


## D.1 Dispatcher orchestration

```java
// dispatch/Dispatcher.java
@Component
class Dispatcher {
    PriorityEngine priorityEngine;
    JunctionArbiter junctionArbiter;
    HeadwayValidator headwayValidator;
    PlatformManager platformManager;
    CommandBus commandBus;

    void resolve(List<Conflict> conflicts, Instant now) {
        for (Conflict c : conflicts) {
            DispatchDecision decision = switch (c.type()) {
                case TRACK_OVERLAP, HEADWAY_VIOLATION -> priorityEngine.decide(c);
                case JUNCTION_CONTENTION -> junctionArbiter.arbitrate(c);
                case PLATFORM_OVERLAP -> platformManager.reassign(c);
            };
            commandBus.dispatch(decision.toCommand());   // HoldTrainCommand, ReleaseTrainCommand, ...
            eventPublisher.publish(new DispatchDecisionRecorded(c, decision));
        }
    }
}
```


## D.2 Priority engine (deterministic, per 06/08)

```java
// dispatch/priority/PriorityEngine.java
@Component
class PriorityEngine {
    DispatchDecision decide(Conflict conflict) {
        TrainOperation a = conflict.trainA(), b = conflict.trainB();
        TrainOperation winner = a.currentPriority() <= b.currentPriority() ? a : b; // lower number = higher priority (06)
        TrainOperation loser = winner == a ? b : a;

        HoldOption hold = new HoldOption(loser, requiredHoldDuration(conflict));
        SidingOption siding = sidingAvailable(loser, conflict) ? new SidingOption(loser, nearestSiding(loser)) : null;

        return (siding != null && hold.duration().compareTo(config.maxAcceptableHold()) > 0)
            ? DispatchDecision.sideline(loser, siding)
            : DispatchDecision.hold(loser, hold.duration());
        // Deterministic: identical (a.priority, b.priority, conflict) always yields the same decision — required for replay (15 §property tests).
    }
}
```


## D.3 Junction arbitration

```java
// dispatch/priority/JunctionArbiter.java
@Component
class JunctionArbiter {
    DispatchDecision arbitrate(Conflict conflict) {
        Junction j = conflict.junction();
        if (junctionLockManager.tryReserve(j.id(), conflict.trainA().id())) {
            return DispatchDecision.proceed(conflict.trainA());
        }
        return DispatchDecision.hold(conflict.trainB(), estimatedClearanceTime(j));
        // Reservation released explicitly on TrainDepartedSection for that junction — see F.2 event consumer.
    }
}
```


## D.4 Platform manager

```java
// dispatch/actions/PlatformManager.java
@Component
class PlatformManager {
    Platform assign(TrainOperation op, Instant now) {
        Station station = op.currentStation();
        Optional<Platform> preferred = platformPreference(op, station);
        Platform chosen = preferred.filter(p -> isFree(p, now)).orElseGet(() -> nextFreePlatform(station, now));
        occupancyRepository.reserve(chosen.id(), op.id(), now, estimatedDeparture(op));
        eventPublisher.publish(new PlatformAssigned(op.id(), chosen.id()));
        return chosen;
    }
}
```


## D.5 Command model & concurrency safety

```java
// dispatch/actions/Command.java — every state change is one of these, never a raw setter call
sealed interface Command permits HoldTrainCommand, ReleaseTrainCommand, AssignPlatformCommand,
        ChangePriorityCommand, InjectDelayCommand, ResolveConflictCommand {}

// dispatch/actions/CommandBus.java
@Component
class CommandBus {
    void dispatch(Command cmd) {
        authorizationService.check(cmd.requiredPermission(), cmd.actor());     // human OR AI actor, same check (03/10)
        TrainOperation op = repository.findByIdForUpdate(cmd.targetId());      // optimistic lock via @Version (§A)
        try {
            CommandHandler<Command> handler = handlerRegistry.forType(cmd.getClass());
            handler.apply(op, cmd);
            repository.save(op);                                              // OptimisticLockException on concurrent conflict
        } catch (OptimisticLockException e) {
            throw new ConcurrentCommandConflictException(cmd, e);
            // e.g. an admin's HoldTrainCommand racing an AI's ReleaseTrainCommand (§75) — the loser retries
            // against fresh state rather than silently overwriting; CommandBus never merges two commands blindly.
        }
        auditService.record(cmd);
        eventPublisher.publish(cmd.toDomainEvent());
    }
}
```


---


# § E — AI, Autopilot & RAG (Phase 7)

> 🤖 Everything here is advisory. `AiToolRegistry`'s WRITE tools ultimately call the exact same `CommandBus` from § D.5 — the AI has no privileged code path around it.


## E.1 Decision proposal contract

```java
// ai/agent/DecisionProposal.java — strict structured output from the LLM, never free text parsed downstream
record DecisionProposal(
    String proposalId,
    ProposedActionType actionType,      // HOLD, RELEASE, ASSIGN_PLATFORM, CHANGE_PRIORITY, REROUTE, APPLY_DELAY
    TrainOperationId targetTrainId,
    Map<String, Object> actionParams,
    String rationale,
    List<CitedRecord> citedEvidence,    // from RAG (§E.5) — every claim traceable to a real record, per 21
    double aiConfidence
) {}
```


## E.2 Severity classification (19) — deterministic, not an LLM call

```java
// ai/policy/SeverityClassifier.java
@Component
class SeverityClassifier {
    Severity classify(DecisionProposal proposal, ClassificationInputs inputs) {
        int score = 0;
        score += inputs.affectedTrainCount() >= 5 ? 40 : inputs.affectedTrainCount() * 6;
        score += inputs.touchesSafetyCriticalResource() ? 35 : 0;    // junction / single-track section
        score += inputs.reversible() ? 0 : 25;
        score += inputs.deviationFromHistoricalNorm() > config.normThreshold() ? 15 : 0;
        score += inputs.aiConfidence() < config.lowConfidenceThreshold() ? 20 : 0; // low confidence escalates, never de-escalates

        Severity result = score >= 70 ? CRITICAL : score >= 45 ? HIGH : score >= 20 ? MEDIUM : LOW;
        auditService.recordClassification(proposal, inputs, result); // classifierInputs stored verbatim (19)
        return result;
        // Pure function of `inputs` — the AI proposal's own self-reported confidence is ONE input among several,
        // never the deciding factor, and this class never calls the LLM (anti-gaming safeguard, 19).
    }
}
```


## E.3 Autonomy policy & approval routing

```java
// ai/policy/AutonomyPolicyService.java
@Component
class AutonomyPolicyService {
    RoutingDecision route(DecisionProposal proposal, Severity severity, SimulationId simId) {
        if (emergencyPauseService.isPaused(simId)) return RoutingDecision.requireApproval("AI_PAUSED"); // 10
        AiMode mode = modeRepository.currentMode(simId); // MANUAL | AUTOPILOT

        boolean autoExecute = switch (mode) {
            case MANUAL    -> severity == MEDIUM || severity == LOW;
            case AUTOPILOT -> severity != CRITICAL;
        };
        return autoExecute ? RoutingDecision.autoExecute() : RoutingDecision.requireApproval(mode + ":" + severity);
        // Table-driven per the approval matrix in 19 — Critical is unreachable by autoExecute in either branch.
    }
}

// ai/policy/AutopilotHealthGuard.java
@Component
class AutopilotHealthGuard {
    @Scheduled(fixedRate = 60_000)
    void evaluate() {
        for (SimulationId simId : activeAutopilotSimulations()) {
            HealthSignals signals = metricsService.recentSignals(simId, window = Duration.ofMinutes(30));
            if (signals.overrideRate() > config.overrideRateThreshold()
                    || signals.avgDelayDelta() > config.delaySpikeThreshold()) {
                modeRepository.setMode(simId, MANUAL);
                eventPublisher.publish(new AIAutopilotDowngraded(simId, signals));
                notificationService.alertAdmins(simId, signals);
            }
        }
    }
}
```


## E.4 Approval workflow

```java
// ai/policy/ApprovalWorkflowService.java
@Component
class ApprovalWorkflowService {
    ApprovalRequest enqueue(DecisionProposal proposal, Severity severity, String reason) {
        ApprovalRequest req = ApprovalRequest.create(proposal, severity, reason, expiresAt = now().plus(config.approvalTtl()));
        approvalRepository.save(req);
        eventPublisher.publish(new AIActionQueuedForApproval(req));
        return req;
    }

    void approve(String requestId, UserId approver) {
        ApprovalRequest req = approvalRepository.findById(requestId);
        if (req.isExpired()) throw new StaleApprovalException(req);
        if (!currentStateStillValid(req.proposal())) {                 // re-check live state before executing (10)
            throw new StaleStateException(req);
        }
        commandBus.dispatch(req.proposal().toCommand());                // § D.5 — same path as any manual admin action
        auditService.recordApproval(req, approver);
    }
}
```


## E.5 RAG on Qdrant

```java
// ai/rag/QdrantCollectionInitializer.java
@Component
class QdrantCollectionInitializer implements ApplicationRunner {
    public void run(ApplicationArguments args) {
        if (!qdrantClient.collectionExists(COLLECTION)) {
            qdrantClient.createCollection(COLLECTION, vectorSize = embeddingModel.dimensions(), distance = COSINE);
        }
    }
}

// ai/rag/EmbeddingIngestionService.java — driven by Kafka events (11), never a nightly batch
@Component
class EmbeddingIngestionService {
    @KafkaListener(topics = {"simulation.audit.events", "train.lifecycle.events"})
    void onEvent(DomainEvent event) {
        if (!isIngestible(event)) return;
        String summary = summarizer.summarize(event);                    // Spring AI ChatClient, short deterministic prompt
        List<TextChunk> chunks = chunker.chunk(summary, maxTokens = 300);
        for (TextChunk chunk : chunks) {
            float[] vector = embeddingModel.embed(chunk.text());
            vectorStore.add(new Document(chunk.text(), Map.of(
                "sourceType", event.sourceType(), "sourceId", event.id(),
                "trainId", event.trainId(), "stationId", event.stationId(),
                "severity", event.severity(), "outcome", event.outcome(),
                "rbacScope", event.rbacScope(), "createdAt", event.occurredAt()
            )));
        }
    }
}

// ai/rag/DocumentIngestionService.java — for non-event sources (policies, ADRs, station notes), per 21
@Component
class DocumentIngestionService {
    TikaDocumentReader tikaReader; // spring-ai-tika-document-reader

    void ingest(Resource policyDoc, Map<String, Object> metadata) {
        List<Document> docs = tikaReader.read(policyDoc);
        vectorStore.accept(chunker.chunk(docs).stream().peek(d -> d.getMetadata().putAll(metadata)).toList());
    }
}

// ai/rag/OperationalMemoryRetriever.java
@Component
class OperationalMemoryRetriever {
    RetrievalAugmentationAdvisor advisor; // spring-ai-rag

    List<CitedRecord> retrieve(String situationDescription, RetrievalFilters filters) {
        SearchRequest request = SearchRequest.query(situationDescription)
            .withTopK(config.topK())
            .withFilterExpression(filters.toQdrantFilter()); // rbacScope, sectionId, trainType, severity, etc. (21)
        return vectorStore.similaritySearch(request).stream()
            .map(CitedRecord::fromDocument)                  // preserves sourceId for mandatory citation (21)
            .toList();
    }
}
```


## E.6 Cold-start seeding — the noted requirement

> 🌱 Directly addresses the noted requirement: the agent should not start with an empty semantic memory. This runs **before** the simulation engine accepts traffic, either as a one-off script or gated behind `simulation.rag.cold-start.enabled`.

```java
// ai/rag/RagColdStartRunner.java
@Component
@ConditionalOnProperty("simulation.rag.cold-start.enabled")
class RagColdStartRunner implements ApplicationRunner {
    HistoricalDataGenerator historicalDataGenerator; // synthesizes plausible past incidents/decisions
                                                       // from the same deterministic templates/seed as § B,
                                                       // OR replays real archived records if a prior environment exists
    DocumentIngestionService documentIngestionService;
    EmbeddingIngestionService embeddingIngestionService;

    public void run(ApplicationArguments args) {
        log.info("RAG cold start: generating and ingesting historical baseline before simulation start");
        List<SyntheticIncident> incidents = historicalDataGenerator.generatePastIncidents(
            count = config.coldStartIncidentCount(), seed = config.seed());
        incidents.forEach(embeddingIngestionService::ingestSynthetic);

        config.policyDocuments().forEach(doc ->
            documentIngestionService.ingest(doc, Map.of("sourceType", "POLICY")));

        log.info("RAG cold start complete: {} incidents, {} policy docs ingested", incidents.size(), config.policyDocuments().size());
    }
    // Ordered before SimulationEngine's own startup via @Order / a dedicated "bootstrap" Spring profile,
    // so the AI Agent has semantic memory available from the very first tick, not an empty index that
    // only starts filling up after the first real incident occurs.
}
```


## E.7 Tool registry (READ/WRITE separation enforced at the type level)

```java
// ai/tools/AiToolRegistry.java
@Component
class AiToolRegistry {
    // READ tools — pure queries, no CommandBus access, safe to expose broadly
    @Tool List<TrainStatus> getTrainStatus(String trainNumber) { ... }
    @Tool List<CitedRecord> searchOperationalHistory(String query, RetrievalFilters filters) { return retriever.retrieve(query, filters); }
    @Tool SimulationResult simulateAction(DecisionProposal proposal) { return dryRunEngine.simulate(proposal); } // never mutates real state

    // WRITE tools — every one is a thin wrapper that ultimately calls CommandBus (§D.5), nothing bypasses it
    @Tool ApprovalOutcome holdTrain(String trainOperationId, int minutes, String justification) {
        DecisionProposal p = DecisionProposal.hold(trainOperationId, minutes, justification);
        return decisionPipeline.submit(p); // -> SeverityClassifier -> AutonomyPolicyService -> CommandBus or ApprovalWorkflowService
    }
    @Tool ApprovalOutcome releaseTrain(String trainOperationId) { ... }
    @Tool ApprovalOutcome assignPlatform(String trainOperationId, String platformId) { ... }
    @Tool ApprovalOutcome changePriority(String trainOperationId, int newPriority) { ... }
    @Tool ApprovalOutcome rerouteTrain(String trainOperationId, String alternateRouteId) { ... }
    @Tool ApprovalOutcome applyOperationalDelay(String trainOperationId, int minutes, String cause) { ... }
}

// ai/agent/DecisionPipeline.java — the single funnel every WRITE tool goes through
@Component
class DecisionPipeline {
    ApprovalOutcome submit(DecisionProposal proposal) {
        ClassificationInputs inputs = inputsCollector.collect(proposal);
        Severity severity = severityClassifier.classify(proposal, inputs);
        RoutingDecision routing = autonomyPolicyService.route(proposal, severity, proposal.simulationId());
        if (routing.autoExecute()) {
            simulationValidator.validateOrThrow(proposal);              // rules/conflict/state validation, unchanged from 03
            commandBus.dispatch(proposal.toCommand());
            return ApprovalOutcome.autoExecuted(proposal, severity);
        }
        ApprovalRequest req = approvalWorkflowService.enqueue(proposal, severity, routing.reason());
        return ApprovalOutcome.pendingApproval(req);
    }
}
```


## E.8 Semantic cache

```java
// ai/agent/SemanticCacheConfig.java
@Configuration
class SemanticCacheConfig {
    @Bean
    Advisor semanticCacheAdvisor(RedisVectorStore cacheStore) {
        return SemanticCacheAdvisor.builder(cacheStore)          // spring-ai-redis-semantic-cache
            .similarityThreshold(0.95)                            // conservative — only near-duplicate situations hit cache
            .ttl(Duration.ofMinutes(10))                          // operational state moves fast; don't serve stale reasoning
            .build();
        // Sits in front of the ChatClient call in the AI Gateway (10) — a repeat of "Platform 3 dwell running long again"
        // skips a full LLM + Qdrant round-trip. Never applied to WRITE-tool execution itself, only to the reasoning step.
    }
}
```


## E.9 Audit

```java
// ai/audit/AiAuditService.java
@Component
class AiAuditService {
    void recordClassification(DecisionProposal p, ClassificationInputs inputs, Severity result) { ... }
    void recordApproval(ApprovalRequest req, UserId approver) { ... }
    void recordExecution(DecisionProposal p, Severity severity, boolean autoExecuted) {
        auditRepository.save(new AiDecisionAuditRecord(
            p.proposalId(), agentId, modelName, promptVersion, mode = currentMode(),
            severity, p.citedEvidence(), toolCallLog(), p, validationResult, simulationDryRunResult,
            autoExecuted, approverIfAny(), Instant.now(), p.simulationId()
        ));
        // Every field from the human approval contract (10) is populated whether or not a human was actually involved —
        // an auto-executed Low-severity hold is exactly as traceable as an approved Critical one.
    }
}
```


---


# § F — Infrastructure (Phases 3, 5, 9)


## F.1 Persistence

```java
// infrastructure/persistence/TrainOperationRepository.java
interface TrainOperationRepository extends JpaRepository<TrainOperation, TrainOperationId> {
    boolean existsFor(TrainId trainId, LocalDate journeyDate);           // idempotency check, § B.1
    @Lock(PESSIMISTIC_WRITE) Optional<TrainOperation> findByIdForUpdate(TrainOperationId id); // § D.5
}
// Track/Platform occupancy repositories back onto the EXCLUDE-constrained tables from § B.3 —
// the constraint is the backstop even if application-level validation has a bug.
```


## F.2 Kafka — publisher & topic-scoped consumers

```java
// infrastructure/kafka/KafkaEventPublisher.java
@Component
class KafkaEventPublisher {
    void publish(DomainEvent event) {
        String topic = topicFor(event.getClass());          // train.lifecycle.events, train.delay.events, ... (11)
        String key = event.aggregateId();                    // trainId / trackSectionId / stationId / junctionId — ordering (11 §42)
        kafkaTemplate.send(topic, key, envelope(event));
    }
}

// infrastructure/kafka/IdempotentConsumer.java — base class every listener extends
abstract class IdempotentConsumer<T extends DomainEvent> {
    @KafkaListener(topics = "#{topicName}")
    void onMessage(EventEnvelope<T> envelope) {
        if (processedEventRepository.alreadyProcessed(envelope.eventId())) return; // 11 §43
        handle(envelope.payload());
        processedEventRepository.markProcessed(envelope.eventId());
    }
    abstract void handle(T event);
}

// Junction release on TrainDepartedSection — example concrete consumer referenced in § D.3
@Component
class JunctionReleaseConsumer extends IdempotentConsumer<TrainDepartedSection> {
    void handle(TrainDepartedSection event) { junctionLockManager.release(event.junctionId(), event.trainId()); }
}
```


## F.3 InfluxDB writer (20)

```java
// infrastructure/influx/InfluxTelemetryWriter.java
@Component
class InfluxTelemetryWriter {
    BlockingQueue<Point> buffer = new LinkedBlockingQueue<>(10_000);

    void writePosition(TrainOperation op, TrainRuntimeState state, Instant now) {
        buffer.offer(Point.measurement("train_position")
            .addTag("trainNumber", op.trainNumber()).addTag("simulationId", op.simulationId().toString())
            .addField("lat", state.lat()).addField("lon", state.lon())
            .addField("speedKmh", state.currentSpeedKmh()).addField("delayMinutes", state.delayMinutes())
            .time(now, WRITE_PRECISION_MS));
        // Never blocks the caller (Position Engine, § C.4) — a background flusher batches from `buffer` on an interval.
    }

    @Scheduled(fixedRate = 2000)
    void flush() {
        List<Point> batch = drain(buffer, maxBatch = 500);
        if (!batch.isEmpty()) influxClient.writePoints(batch); // failures logged + retried, never propagated to the engine (20)
    }
}
```


## F.4 WebSocket live projection (12)

```java
// infrastructure/websocket/LiveProjectionGateway.java
@Component
class LiveProjectionGateway {
    @KafkaListener(topics = {"train.lifecycle.events", "train.position.events", "train.delay.events"})
    void onEvent(DomainEvent event) {
        CompactTrainUpdate update = projector.toCompact(event);       // full internal event -> small DTO, 12 §62
        messagingTemplate.convertAndSend("/topic/trains/" + update.trainNumber(), update);
    }
}
```


## F.5 Multi-instance safety (leader election)

```java
// infrastructure/persistence/SimulationOwnershipLock.java
@Component
class SimulationOwnershipLock {
    boolean tryAcquire(SimulationId id, String instanceId) {
        return redisTemplate.opsForValue().setIfAbsent("sim-owner:" + id, instanceId, Duration.ofSeconds(30));
        // Renewed on a heartbeat; SimulationEngine.tick() only runs if this instance currently holds the lock —
        // prevents two nodes independently advancing the same simulation clock (§74).
    }
}
```


---


# § G — API Layer (Phase 5)

```java
// api/SimulationController.java
@RestController @RequestMapping("/simulations")
class SimulationController {
    @PostMapping ResponseEntity<Simulation> create(@RequestBody CreateSimulationRequest req) { ... }
    @PostMapping("/{id}/start") ResponseEntity<Void> start(@PathVariable SimulationId id) { ... }
    @PostMapping("/{id}/pause") ResponseEntity<Void> pause(@PathVariable SimulationId id) { ... }
    @PatchMapping("/{id}/speed") ResponseEntity<Void> setSpeed(@PathVariable SimulationId id, @RequestBody SpeedRequest req) { ... }
}

// api/OperationsController.java
@RestController @RequestMapping("/operations")
class OperationsController {
    @GetMapping("/trains/{trainNumber}/live") ResponseEntity<LiveTrainView> live(@PathVariable String trainNumber) { ... }
    @PostMapping("/trains/{id}/hold") ResponseEntity<ApprovalOutcome> hold(@PathVariable String id, @RequestBody HoldRequest req) {
        return ResponseEntity.ok(decisionPipeline.submit(DecisionProposal.hold(id, req.minutes(), req.justification(), actor = HUMAN)));
        // Same DecisionPipeline (§E.7) an AI WRITE tool uses — human admin actions and AI proposals converge on one funnel.
    }
}

// api/AiController.java
@RestController @RequestMapping("/ai")
class AiController {
    @GetMapping("/recommendations") Page<ApprovalRequest> pending(Pageable pageable) { ... }
    @PostMapping("/recommendations/{id}/approve") ResponseEntity<Void> approve(@PathVariable String id, Principal approver) { ... }
    @PostMapping("/mode") ResponseEntity<Void> setMode(@RequestBody SetModeRequest req) { ... }         // 19
    @PostMapping("/emergency-pause") ResponseEntity<Void> emergencyPause(@RequestBody PauseRequest req) { ... } // 10
}
```


---


# § H — Configuration

```java
// config/SimulationProperties.java
@ConfigurationProperties(prefix = "simulation")
record SimulationProperties(
    ClockConfig clock,
    GenerationConfig generation,
    DelayConfig delay,
    ConflictConfig conflict,
    AiConfig ai,           // mode, emergencyPause, severity.thresholds.*
    RagConfig rag,          // qdrant.collection, coldStart.enabled, coldStart.incidentCount
    InfluxConfig influx
) {}
```


---


## Implementation order (ties the LLD above to the phased roadmap)

1. § A domain model + migrations (incl. the EXCLUDE constraint, § B.3) — Phase 1.
1. § B generation engine, proven against a small template set before scaling up — Phase 2.
1. § C.1–C.5 clock + engine + position + delay — Phase 3.
1. § C.6 delay propagation, § D dispatcher/priority/junction/platform — Phase 4.
1. § F.2–F.4 Kafka + WebSocket projection — Phase 5.
1. § C.7 snapshots/replay — Phase 6.
1. § E.1–E.4 severity/autonomy/approval (shadow mode first, per 19), then § E.5–E.6 RAG + Qdrant + cold-start seeding, then § E.7–E.9 tools/cache/audit — Phase 7.
1. § B.6 OR-Tools optimizer — Phase 8.
1. § F.5 leader election, load/chaos testing, Kubernetes manifests — Phase 9.
