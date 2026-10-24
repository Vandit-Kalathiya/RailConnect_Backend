package com.railconnect.simulation_service.simulation.engine;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.occupancy.PlatformManager;
import com.railconnect.simulation_service.simulation.occupancy.TrackManager;
import com.railconnect.simulation_service.simulation.position.PositionEngine;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SimulationEngine {

    private final SimulationClock clock;
    private final TrainRuntimeManager trainRuntimeManager;
    private final PositionEngine positionEngine;
    private final TrackManager trackManager;
    private final PlatformManager platformManager;

    private final SimulationRepository simulationRepository;
    private final TrainOperationRepository trainOperationRepository;
    private final ScheduleStopRepository scheduleStopRepository;

    private final com.railconnect.simulation_service.events.SimulationEventPublisher simulationEventPublisher;
    private final com.railconnect.simulation_service.telemetry.InfluxTelemetryService influxTelemetryService;
    private final com.railconnect.simulation_service.websocket.SimulationWebSocketPublisher simulationWebSocketPublisher;

    private volatile UUID activeSimulationId;
    private volatile boolean running = false;
    private volatile long lastTickDurationNanos = 0L;
    private volatile long simulationLagMs = 0L;

    public synchronized void startSimulation(UUID simulationId, Instant startTime, double speed) {
        this.activeSimulationId = simulationId;
        final Instant effectiveStartTime = (startTime != null) ? startTime : Instant.now();
        clock.initialize(effectiveStartTime, speed, speed == 1.0 ? ClockMode.REAL_TIME : ClockMode.ACCELERATED);

        trainRuntimeManager.clear();
        trackManager.clear();
        platformManager.clear();

        // Load active operations for this simulation
        List<TrainOperation> operations = trainOperationRepository.findActiveOperationsBySimulationId(simulationId);
        for (TrainOperation op : operations) {
            TrainRuntimeState state = TrainRuntimeState.fromOperation(op);

            // Populate initial track section, platform, and GPS coordinates from first stop
            List<ScheduleStop> stops = scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(op.getId());
            if (!stops.isEmpty()) {
                ScheduleStop firstStop = stops.get(0);
                state.setCurrentStationCode(firstStop.getStationCode());
                state.setCurrentPlatformNumber(firstStop.getPlatformNumber() != null ? firstStop.getPlatformNumber() : "1");
                state.setCurrentStationId(firstStop.getId());

                com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.Coordinate c =
                        com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.getCoordinate(firstStop.getStationCode());
                state.setLatitude(c.latitude());
                state.setLongitude(c.longitude());

                if (stops.size() >= 2) {
                    ScheduleStop secondStop = stops.get(1);
                    state.setNextStationCode(secondStop.getStationCode());
                    state.setNextStationId(secondStop.getId());
                    state.setCurrentSectionId(UUID.randomUUID());
                }
            }

            trainRuntimeManager.register(state);
        }

        this.running = true;

        simulationRepository.findById(simulationId).ifPresent(sim -> {
            sim.setStatus(SimulationStatus.RUNNING);
            sim.setClockMode(clock.getMode());
            sim.setSpeedFactor(speed);
            sim.setStartTime(Instant.now());
            sim.setSimulationTime(effectiveStartTime);
            simulationRepository.save(sim);
        });

        log.info("Simulation started: id={}, startTime={}, speed={}, activeTrains={}",
                simulationId, effectiveStartTime, speed, operations.size());
    }

    public synchronized void pauseSimulation() {
        clock.pause();
        if (activeSimulationId != null) {
            simulationRepository.findById(activeSimulationId).ifPresent(sim -> {
                sim.setStatus(SimulationStatus.PAUSED);
                sim.setSimulationTime(clock.getSimulationTime());
                simulationRepository.save(sim);
            });
        }
        log.info("Simulation paused at virtual time: {}", clock.getSimulationTime());
    }

    public synchronized void resumeSimulation() {
        clock.resume();
        if (activeSimulationId != null) {
            simulationRepository.findById(activeSimulationId).ifPresent(sim -> {
                sim.setStatus(SimulationStatus.RUNNING);
                simulationRepository.save(sim);
            });
        }
        log.info("Simulation resumed at virtual time: {}", clock.getSimulationTime());
    }

    public synchronized void stopSimulation() {
        this.running = false;
        clock.pause();
        if (activeSimulationId != null) {
            simulationRepository.findById(activeSimulationId).ifPresent(sim -> {
                sim.setStatus(SimulationStatus.STOPPED);
                sim.setEndTime(Instant.now());
                simulationRepository.save(sim);
            });
        }
        log.info("Simulation stopped");
    }

    public synchronized void setSpeed(double speedFactor) {
        clock.setSpeed(speedFactor);
        if (activeSimulationId != null) {
            simulationRepository.findById(activeSimulationId).ifPresent(sim -> {
                sim.setSpeedFactor(speedFactor);
                sim.setClockMode(clock.getMode());
                simulationRepository.save(sim);
            });
        }
    }

    @Scheduled(fixedDelayString = "${simulation.tick.interval:1000}")
    public void scheduledTick() {
        if (running && !clock.isPaused()) {
            tick();
        }
    }

    @Transactional
    public void tick() {
        long tickStart = System.nanoTime();
        Instant now = clock.getSimulationTime();

        List<TrainRuntimeState> states = trainRuntimeManager.getActiveStates();

        for (TrainRuntimeState state : states) {
            processTrainState(state, now);
            if (activeSimulationId != null) {
                simulationWebSocketPublisher.broadcastTrainUpdate(state.getTrainOperationId(), state);
                influxTelemetryService.recordTrainTelemetry(activeSimulationId, state);
                simulationEventPublisher.publishTrainState(new com.railconnect.simulation_service.events.TrainStateChangedEvent(
                        state.getTrainOperationId(),
                        state.getTrainNumber(),
                        state.getState(),
                        state.getCurrentStationId(),
                        state.getNextStationId(),
                        state.getCurrentSectionId(),
                        state.getCurrentPlatformId(),
                        state.getCurrentSpeedKmh(),
                        state.getDelayMinutes(),
                        state.getLatitude(),
                        state.getLongitude(),
                        now
                ));
            }
        }

        long tickEnd = System.nanoTime();
        this.lastTickDurationNanos = tickEnd - tickStart;
        this.simulationLagMs = Math.max(0, Duration.between(now, Instant.now()).toMillis());

        if (activeSimulationId != null) {
            com.railconnect.simulation_service.events.ClockTickEvent tickEvent = new com.railconnect.simulation_service.events.ClockTickEvent(
                    activeSimulationId,
                    now,
                    clock.getSpeed(),
                    clock.getMode(),
                    lastTickDurationNanos,
                    simulationLagMs,
                    states.size(),
                    Instant.now()
            );
            simulationWebSocketPublisher.broadcastTick(activeSimulationId, tickEvent);
            simulationEventPublisher.publishClockTick(tickEvent);
            influxTelemetryService.recordSimulationPerformance(activeSimulationId, clock.getMode(), states.size(), lastTickDurationNanos, simulationLagMs);
        }
    }

    private void processTrainState(TrainRuntimeState state, Instant now) {
        TrainLifecycleState currentLifecycle = state.getState();

        // 1. SCHEDULED -> READY -> BOARDING -> DEPARTED -> RUNNING
        if (currentLifecycle == TrainLifecycleState.SCHEDULED) {
            if (state.getScheduledDepartureTime() != null && !now.isBefore(state.getScheduledDepartureTime())) {
                state.setState(TrainLifecycleState.READY);
                state.setState(TrainLifecycleState.BOARDING);
                state.setState(TrainLifecycleState.DEPARTED);
                state.setState(TrainLifecycleState.RUNNING);
                state.setActualDepartureTime(now);
                if (state.getCurrentSectionId() != null) {
                    trackManager.occupySection(state.getCurrentSectionId(), state.getTrainOperationId());
                }
            }
            return;
        }

        // 2. RUNNING / APPROACHING_STATION / DELAYED -> Advance position
        if (currentLifecycle == TrainLifecycleState.RUNNING ||
            currentLifecycle == TrainLifecycleState.APPROACHING_STATION ||
            currentLifecycle == TrainLifecycleState.DELAYED) {

            positionEngine.advance(state, now);

            if (positionEngine.hasArrivedAtNextStation(state)) {
                handleStationArrival(state, now);
            }
            return;
        }

        // 3. DWELLING -> Check if dwell complete and ready for departure
        if (currentLifecycle == TrainLifecycleState.DWELLING) {
            if (state.getDwellUntil() != null && !now.isBefore(state.getDwellUntil())) {
                handleStationDeparture(state, now);
            }
        }
    }

    private void handleStationArrival(TrainRuntimeState state, Instant now) {
        state.setState(TrainLifecycleState.ARRIVED);
        state.setActualArrivalTime(now);

        // Release previous section
        if (state.getCurrentSectionId() != null) {
            trackManager.releaseSection(state.getCurrentSectionId(), state.getTrainOperationId());
        }

        List<ScheduleStop> stops = scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(state.getTrainOperationId());
        int nextSeq = state.getCurrentStopSequence() + 1;
        state.setCurrentStopSequence(nextSeq);

        Optional<ScheduleStop> currentStopOpt = stops.stream().filter(s -> s.getStopSequence() == nextSeq).findFirst();
        String stationCode = currentStopOpt.map(ScheduleStop::getStationCode).filter(s -> s != null && !s.isBlank())
                .orElse(state.getNextStationCode() != null ? state.getNextStationCode() : "STN");
        String platform = currentStopOpt.map(ScheduleStop::getPlatformNumber).filter(p -> p != null && !p.isBlank())
                .orElse("1");

        platformManager.assignPlatform(stationCode, state.getTrainOperationId());
        state.setCurrentPlatformId(UUID.randomUUID());
        state.setCurrentStationCode(stationCode);
        state.setCurrentPlatformNumber(platform);
        state.setPercentThroughSection(0.0);

        com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.Coordinate stnCoord =
                com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.getCoordinate(stationCode);
        state.setLatitude(stnCoord.latitude());
        state.setLongitude(stnCoord.longitude());

        if (currentStopOpt.isPresent() && currentStopOpt.get().isDestination()) {
            state.setState(TrainLifecycleState.ARRIVED_DESTINATION);
            state.setState(TrainLifecycleState.COMPLETED);
            platformManager.releasePlatform(stationCode, platform, state.getTrainOperationId());
            return;
        }

        // Intermediate dwell
        state.setState(TrainLifecycleState.DWELLING);
        int dwellSeconds = currentStopOpt.map(ScheduleStop::getDwellDurationSeconds).filter(d -> d > 0).orElse(180);
        state.setDwellUntil(now.plusSeconds(dwellSeconds));

        // Prepare next leg
        Optional<ScheduleStop> nextStopOpt = stops.stream().filter(s -> s.getStopSequence() == nextSeq + 1).findFirst();
        if (nextStopOpt.isPresent()) {
            state.setNextStationCode(nextStopOpt.get().getStationCode());
            state.setNextStationId(nextStopOpt.get().getId());
            state.setCurrentSectionId(UUID.randomUUID());
        }
    }

    private void handleStationDeparture(TrainRuntimeState state, Instant now) {
        state.setState(TrainLifecycleState.DEPARTED);
        state.setState(TrainLifecycleState.RUNNING);
        state.setPercentThroughSection(0.0);

        String stationCode = state.getCurrentStationCode() != null ? state.getCurrentStationCode() : "STN";
        String platform = state.getCurrentPlatformNumber() != null ? state.getCurrentPlatformNumber() : "1";
        platformManager.releasePlatform(stationCode, platform, state.getTrainOperationId());
        state.setCurrentPlatformId(null);

        if (state.getCurrentSectionId() != null) {
            trackManager.occupySection(state.getCurrentSectionId(), state.getTrainOperationId());
        }
    }

    public boolean isRunning() {
        return running;
    }

    public long getLastTickDurationNanos() {
        return lastTickDurationNanos;
    }

    public long getSimulationLagMs() {
        return simulationLagMs;
    }
}
