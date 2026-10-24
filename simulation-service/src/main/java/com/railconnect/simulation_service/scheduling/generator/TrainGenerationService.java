package com.railconnect.simulation_service.scheduling.generator;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.network.RailwayNetworkGraph;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.GenerationRunRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictResolver;
import com.railconnect.simulation_service.scheduling.conflict.ConflictValidator;
import com.railconnect.simulation_service.scheduling.conflict.ResolutionResult;
import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import com.railconnect.simulation_service.scheduling.timetable.TimetableCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TrainGenerationService {

    private final GenerationHorizonCalculator horizonCalculator;
    private final MasterCatalogService masterCatalogService;
    private final TrainOperationRepository operationRepository;
    private final ScheduleStopRepository scheduleStopRepository;
    private final GenerationRunRepository runRepository;
    private final SimulationRepository simulationRepository;

    private final RouteGenerator routeGenerator;
    private final TimetableCalculator timetableCalculator;
    private final ConflictValidator conflictValidator;
    private final ConflictResolver conflictResolver;

    private static final UUID DEFAULT_SIMULATION_ID = UUID.fromString("a0000000-0000-4000-8000-000000000001");

    @Transactional
    public GenerationRun runGeneration(UUID simulationId, int horizonDays, GenerationMode mode, long seed) {
        log.info("Starting train generation job: simulationId={}, horizonDays={}, mode={}, seed={}",
                simulationId, horizonDays, mode, seed);

        if (simulationId != null && !simulationRepository.existsById(simulationId)) {
            if (DEFAULT_SIMULATION_ID.equals(simulationId)) {
                simulationRepository.save(com.railconnect.simulation_service.domain.simulation.Simulation.builder()
                        .id(DEFAULT_SIMULATION_ID)
                        .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                        .status(com.railconnect.simulation_service.domain.simulation.SimulationStatus.CREATED)
                        .clockMode(com.railconnect.simulation_service.domain.simulation.ClockMode.REAL_TIME)
                        .speedFactor(1.0)
                        .seed(seed)
                        .simulationTime(java.time.Instant.now())
                        .build());
                log.info("Auto-initialized default simulation for generation run: {}", DEFAULT_SIMULATION_ID);
            } else {
                throw new com.railconnect.simulation_service.domain.exception.SimulationDomainException("Simulation not found: " + simulationId);
            }
        }

        GenerationRun run = GenerationRun.start(simulationId, mode, seed);
        run = runRepository.save(run);

        if (mode == GenerationMode.OFF) {
            run.complete("Generation mode is OFF. No operations generated.");
            return runRepository.save(run);
        }

        try {
            List<StationCatalogDto> stations = masterCatalogService.getAllStations();
            List<TrainCatalogDto> activeTrains = masterCatalogService.getAllTrains();
            RailwayNetworkGraph networkGraph = RailwayNetworkGraph.buildFromCatalog(stations, activeTrains);

            DateRange horizon = horizonCalculator.calculateHorizon(LocalDate.now(), horizonDays);

            for (LocalDate date : horizon.toDatesList()) {
                String dayOfWeek = date.getDayOfWeek().name().substring(0, 3).toUpperCase();

                for (TrainCatalogDto train : activeTrains) {
                    if (train.getRunsOnDays() != null && !train.getRunsOnDays().toUpperCase().contains(dayOfWeek)) {
                        continue;
                    }

                    // Idempotency guard: skip if operation already exists
                    if (operationRepository.existsByTrainIdAndJourneyDateAndSimulationId(train.getId(), date, simulationId)) {
                        run.incrementSkipped();
                        continue;
                    }

                    int priority = resolvePriority(train.getTrainType());
                    java.time.LocalTime depTime = resolveFirstDepartureTime(train);

                    CandidateOperation candidate = new CandidateOperation(
                            train,
                            date,
                            simulationId,
                            priority,
                            depTime
                    );

                    try {
                        UUID operationId = UUID.randomUUID();
                        Timetable timetable;

                        if (train.getSchedules() != null && train.getSchedules().size() >= 2) {
                            timetable = timetableCalculator.calculateFromCatalogSchedules(operationId, train.getSchedules(), date);
                        } else {
                            Route route = routeGenerator.resolveRoute(candidate, networkGraph);
                            timetable = timetableCalculator.calculate(operationId, route, date);
                            List<Conflict> conflicts = conflictValidator.validate(candidate, timetable, route);

                            if (!conflicts.isEmpty()) {
                                ResolutionResult resolution = conflictResolver.resolve(candidate, timetable, route, conflicts);
                                if (resolution.rejected()) {
                                    log.warn("Rejected generation candidate train={}, date={}, reason={}",
                                            train.getTrainNumber(), date, resolution.rejectionReason());
                                    run.incrementRejected();
                                    continue;
                                }
                                timetable = resolution.timetable();
                            }
                        }

                        if (mode == GenerationMode.DRY_RUN) {
                            run.incrementGenerated();
                            continue;
                        }

                        // Persist train operation and operational schedule stops
                        TrainOperation operation = TrainOperation.builder()
                                .id(operationId)
                                .trainId(train.getId())
                                .trainNumber(train.getTrainNumber())
                                .trainName(train.getTrainName())
                                .trainType(train.getTrainType())
                                .sourceStationCode(train.getSourceStationCode())
                                .destinationStationCode(train.getDestinationStationCode())
                                .currentStationCode(train.getSourceStationCode())
                                .journeyDate(date)
                                .simulationId(simulationId)
                                .state(TrainLifecycleState.SCHEDULED)
                                .currentPriority(priority)
                                .scheduledDepartureTime(timetable.departureTime())
                                .scheduledArrivalTime(timetable.arrivalTime())
                                .delayMinutes(0)
                                .build();

                        operationRepository.save(operation);
                        scheduleStopRepository.saveAll(timetable.stops());

                        run.incrementGenerated();
                    } catch (Exception e) {
                        log.error("Failed to generate operation for train={}, date={}: {}", train.getTrainNumber(), date, e.getMessage(), e);
                        run.incrementFailed();
                    }
                }
            }

            run.complete(String.format("Successfully completed generation: %d generated, %d skipped, %d rejected, %d failed",
                    run.getGeneratedCount(), run.getSkippedCount(), run.getRejectedCount(), run.getFailedCount()));
        } catch (Exception e) {
            log.error("Fatal error during train generation: {}", e.getMessage(), e);
            run.fail("Fatal generation error: " + e.getMessage());
        }

        return runRepository.save(run);
    }

    private int resolvePriority(String trainType) {
        if (trainType == null) return 3;
        String t = trainType.toUpperCase();
        if (t.contains("VANDE") || t.contains("RAJDHANI")) return 1;
        if (t.contains("SHATABDI") || t.contains("TEJAS") || t.contains("DURONTO")) return 2;
        if (t.contains("SUPERFAST")) return 3;
        if (t.contains("EXPRESS") || t.contains("MAIL")) return 4;
        if (t.contains("PASSENGER")) return 5;
        return 3;
    }

    private java.time.LocalTime resolveFirstDepartureTime(TrainCatalogDto train) {
        if (train.getSchedules() != null && !train.getSchedules().isEmpty()) {
            String depStr = train.getSchedules().get(0).getDepartureTime();
            if (depStr != null && !depStr.isBlank()) {
                try {
                    String clean = depStr.trim();
                    if (clean.length() >= 5) {
                        return java.time.LocalTime.parse(clean.substring(0, 5));
                    }
                    return java.time.LocalTime.parse(clean);
                } catch (Exception ignored) {
                }
            }
        }
        return java.time.LocalTime.of(6, 0);
    }
}
