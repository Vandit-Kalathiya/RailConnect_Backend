package com.railconnect.simulation_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.ScheduleCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.controller.dto.DeployAdhocTrainRequest;
import com.railconnect.simulation_service.controller.dto.ScheduleSimulationTrainRequest;
import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.network.StationCoordinatesHelper;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.generator.GenerationMode;
import com.railconnect.simulation_service.scheduling.generator.TrainGenerationService;
import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import com.railconnect.simulation_service.scheduling.timetable.TimetableCalculator;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/trains")
@RequiredArgsConstructor
@Slf4j
public class TrainOperationController {

    private final TrainOperationRepository trainOperationRepository;
    private final ScheduleStopRepository scheduleStopRepository;
    private final DelayEventRepository delayEventRepository;
    private final TrainRuntimeManager trainRuntimeManager;
    private final MasterCatalogService masterCatalogService;
    private final TimetableCalculator timetableCalculator;
    private final TrainGenerationService trainGenerationService;
    private final SimulationClock simulationClock;
    private final SimulationRepository simulationRepository;

    @GetMapping
    public ResponseEntity<List<TrainOperation>> listTrains(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(trainOperationRepository.findBySimulationId(simulationId));
    }

    @GetMapping("/live")
    public ResponseEntity<List<TrainRuntimeState>> listLiveTrains(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(trainRuntimeManager.getActiveStates());
    }

    @GetMapping("/{operationId}")
    public ResponseEntity<TrainRuntimeState> getLiveTrain(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        TrainRuntimeState state = trainRuntimeManager.get(operationId);
        if (state != null) {
            return ResponseEntity.ok(state);
        }
        return trainOperationRepository.findById(operationId)
                .map(TrainRuntimeState::fromOperation)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("Train operation not found: " + operationId));
    }

    @GetMapping("/{operationId}/stops")
    public ResponseEntity<List<ScheduleStop>> getStops(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        return ResponseEntity.ok(scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(operationId));
    }

    @GetMapping("/{operationId}/delays")
    public ResponseEntity<List<DelayEvent>> getDelays(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        return ResponseEntity.ok(delayEventRepository.findByTrainOperationIdOrderByStartTimeAsc(operationId));
    }

    // =========================================================================
    // Admin Mutation & Scheduling Endpoints
    // =========================================================================

    @PostMapping("/schedule")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    @Transactional
    public ResponseEntity<TrainOperation> scheduleTrain(
            @PathVariable UUID simulationId,
            @Valid @RequestBody ScheduleSimulationTrainRequest request) {

        ensureSimulationExists(simulationId);

        String trainNumberOrId = request.trainNumber().trim();
        TrainCatalogDto train = masterCatalogService.getTrainByNumber(trainNumberOrId);
        if (train == null) {
            train = masterCatalogService.getTrainById(trainNumberOrId);
        }
        if (train == null) {
            // Force refresh cache once and retry
            masterCatalogService.refreshCaches();
            train = masterCatalogService.getTrainByNumber(trainNumberOrId);
            if (train == null) {
                train = masterCatalogService.getTrainById(trainNumberOrId);
            }
        }
        if (train == null) {
            throw new ResourceNotFoundException("Catalog train not found for: " + trainNumberOrId);
        }

        LocalDate journeyDate = request.journeyDate() != null ? request.journeyDate() : LocalDate.now(ZoneId.of("Asia/Kolkata"));

        // Check for existing operation for this train and journey date in this simulation
        Optional<TrainOperation> existingOpt = trainOperationRepository.findByTrainIdAndJourneyDateAndSimulationId(
                train.getId(), journeyDate, simulationId);
        if (existingOpt.isEmpty()) {
            existingOpt = trainOperationRepository.findBySimulationIdAndTrainNumberAndJourneyDate(
                    simulationId, train.getTrainNumber(), journeyDate);
        }

        UUID operationId = existingOpt.map(TrainOperation::getId).orElseGet(UUID::randomUUID);

        int priority = request.priority() != null ? request.priority() : resolvePriority(train.getTrainType());

        // Resolve or build timetable
        List<ScheduleCatalogDto> schedules = train.getSchedules();
        if (schedules == null || schedules.size() < 2) {
            schedules = masterCatalogService.getTrainSchedule(train.getId());
        }

        Timetable timetable;
        if (schedules != null && schedules.size() >= 2) {
            timetable = timetableCalculator.calculateFromCatalogSchedules(operationId, schedules, journeyDate);
        } else {
            // Default 2 stops
            ScheduleCatalogDto s1 = ScheduleCatalogDto.builder()
                    .stationCode(train.getSourceStationCode())
                    .stopNumber(1)
                    .departureTime("06:00")
                    .distanceKm(0)
                    .dayNumber(1)
                    .build();
            ScheduleCatalogDto s2 = ScheduleCatalogDto.builder()
                    .stationCode(train.getDestinationStationCode())
                    .stopNumber(2)
                    .arrivalTime("12:00")
                    .distanceKm(350)
                    .dayNumber(1)
                    .build();
            timetable = timetableCalculator.calculateFromCatalogSchedules(operationId, List.of(s1, s2), journeyDate);
        }

        Instant scheduledDep = timetable.departureTime();
        if (request.departureTimeOverride() != null && !request.departureTimeOverride().isBlank()) {
            try {
                LocalTime overrideTime = LocalTime.parse(request.departureTimeOverride().trim().substring(0, 5));
                scheduledDep = journeyDate.atTime(overrideTime).toInstant(ZoneOffset.UTC);
                // Synchronize overridden schedule departure to train-catalog so user search immediately reflects it
                masterCatalogService.syncDepartureTimeOverride(train.getId(), request.departureTimeOverride().trim());
            } catch (Exception ignored) {
            }
        }

        TrainOperation operationToSave;
        if (existingOpt.isPresent()) {
            TrainOperation existing = existingOpt.get();
            // Delete previous schedule stops and unregister previous runtime state
            scheduleStopRepository.deleteByTrainOperationId(operationId);
            scheduleStopRepository.flush();
            trainRuntimeManager.unregister(operationId);

            existing.setTrainNumber(train.getTrainNumber());
            existing.setTrainName(train.getTrainName());
            existing.setTrainType(train.getTrainType());
            existing.setSourceStationCode(train.getSourceStationCode());
            existing.setDestinationStationCode(train.getDestinationStationCode());
            existing.setCurrentStationCode(train.getSourceStationCode());
            existing.setCurrentPlatformNumber("1");
            existing.setCurrentPriority(priority);
            existing.setScheduledDepartureTime(scheduledDep);
            existing.setScheduledArrivalTime(timetable.arrivalTime());
            existing.setState(TrainLifecycleState.SCHEDULED);
            existing.setDelayMinutes(0);

            operationToSave = existing;
        } else {
            operationToSave = TrainOperation.builder()
                    .id(operationId)
                    .trainId(train.getId())
                    .trainNumber(train.getTrainNumber())
                    .trainName(train.getTrainName())
                    .trainType(train.getTrainType())
                    .sourceStationCode(train.getSourceStationCode())
                    .destinationStationCode(train.getDestinationStationCode())
                    .currentStationCode(train.getSourceStationCode())
                    .currentPlatformNumber("1")
                    .journeyDate(journeyDate)
                    .simulationId(simulationId)
                    .state(TrainLifecycleState.SCHEDULED)
                    .currentPriority(priority)
                    .scheduledDepartureTime(scheduledDep)
                    .scheduledArrivalTime(timetable.arrivalTime())
                    .delayMinutes(0)
                    .build();
        }

        TrainOperation saved = trainOperationRepository.saveAndFlush(operationToSave);
        scheduleStopRepository.saveAll(timetable.stops());

        // Register into active runtime state immediately
        TrainRuntimeState runtimeState = TrainRuntimeState.fromOperation(saved);
        if (!timetable.stops().isEmpty()) {
            ScheduleStop firstStop = timetable.stops().get(0);
            runtimeState.setCurrentStationCode(firstStop.getStationCode());
            runtimeState.setCurrentPlatformNumber("1");
            runtimeState.setCurrentStationId(firstStop.getId());

            StationCoordinatesHelper.Coordinate c = StationCoordinatesHelper.getCoordinate(firstStop.getStationCode());
            runtimeState.setLatitude(c.latitude());
            runtimeState.setLongitude(c.longitude());

            if (timetable.stops().size() >= 2) {
                ScheduleStop secondStop = timetable.stops().get(1);
                runtimeState.setNextStationCode(secondStop.getStationCode());
                runtimeState.setNextStationId(secondStop.getId());
                runtimeState.setCurrentSectionId(UUID.randomUUID());
            }
        }

        // If departure time has arrived/passed and autoStartIfPast is enabled, advance to RUNNING
        boolean autoStart = request.autoStartIfPast() == null || request.autoStartIfPast();
        Instant currentSimTime = simulationClock.getSimulationTime();
        if (autoStart && currentSimTime != null && !currentSimTime.isBefore(scheduledDep)) {
            runtimeState.setState(TrainLifecycleState.RUNNING);
            runtimeState.setActualDepartureTime(currentSimTime);
        }

        trainRuntimeManager.register(runtimeState);

        log.info("Scheduled train {} ({}) for simulation {} on journey date {}",
                saved.getTrainNumber(), saved.getTrainName(), simulationId, journeyDate);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/sync-catalog")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<GenerationRun> syncCatalog(
            @PathVariable UUID simulationId) {
        ensureSimulationExists(simulationId);
        masterCatalogService.refreshCaches();
        GenerationRun run = trainGenerationService.runGeneration(simulationId, 1, GenerationMode.ON, 42L);
        return ResponseEntity.ok(run);
    }

    @PostMapping("/deploy-adhoc")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    @Transactional
    public ResponseEntity<TrainOperation> deployAdhoc(
            @PathVariable UUID simulationId,
            @Valid @RequestBody DeployAdhocTrainRequest request) {

        ensureSimulationExists(simulationId);

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        String adhocTrainId = "adhoc-" + request.trainNumber().trim();

        Optional<TrainOperation> existingOpt = trainOperationRepository.findByTrainIdAndJourneyDateAndSimulationId(
                adhocTrainId, today, simulationId);
        if (existingOpt.isEmpty()) {
            existingOpt = trainOperationRepository.findBySimulationIdAndTrainNumberAndJourneyDate(
                    simulationId, request.trainNumber().trim(), today);
        }

        UUID operationId = existingOpt.map(TrainOperation::getId).orElseGet(UUID::randomUUID);

        List<ScheduleCatalogDto> catalogStops = new ArrayList<>();
        int seq = 1;

        // Origin stop
        String depTime = request.departureTime() != null ? request.departureTime() : "06:00";
        catalogStops.add(ScheduleCatalogDto.builder()
                .stationCode(request.sourceStationCode().trim().toUpperCase())
                .stopNumber(seq++)
                .departureTime(depTime)
                .distanceKm(0)
                .dayNumber(1)
                .build());

        // Intermediate stops
        if (request.intermediateStops() != null) {
            for (DeployAdhocTrainRequest.AdhocStopDto st : request.intermediateStops()) {
                catalogStops.add(ScheduleCatalogDto.builder()
                        .stationCode(st.stationCode().trim().toUpperCase())
                        .stopNumber(seq++)
                        .arrivalTime(st.arrivalTime())
                        .departureTime(st.departureTime())
                        .distanceKm(st.distanceKm())
                        .dayNumber(1)
                        .build());
            }
        }

        // Terminus stop
        catalogStops.add(ScheduleCatalogDto.builder()
                .stationCode(request.destinationStationCode().trim().toUpperCase())
                .stopNumber(seq)
                .arrivalTime("12:00")
                .distanceKm(300)
                .dayNumber(1)
                .build());

        Timetable timetable = timetableCalculator.calculateFromCatalogSchedules(operationId, catalogStops, today);

        int priority = request.priority() != null ? request.priority() : 3;

        TrainOperation operationToSave;
        if (existingOpt.isPresent()) {
            TrainOperation existing = existingOpt.get();
            scheduleStopRepository.deleteByTrainOperationId(operationId);
            scheduleStopRepository.flush();
            trainRuntimeManager.unregister(operationId);

            existing.setTrainNumber(request.trainNumber().trim());
            existing.setTrainName(request.trainName().trim());
            existing.setTrainType(request.trainType() != null ? request.trainType().trim() : "SPECIAL");
            existing.setSourceStationCode(request.sourceStationCode().trim().toUpperCase());
            existing.setDestinationStationCode(request.destinationStationCode().trim().toUpperCase());
            existing.setCurrentStationCode(request.sourceStationCode().trim().toUpperCase());
            existing.setCurrentPlatformNumber("1");
            existing.setCurrentPriority(priority);
            existing.setScheduledDepartureTime(timetable.departureTime());
            existing.setScheduledArrivalTime(timetable.arrivalTime());
            existing.setActualDepartureTime(Instant.now());
            existing.setState(TrainLifecycleState.RUNNING);
            existing.setDelayMinutes(0);

            operationToSave = existing;
        } else {
            operationToSave = TrainOperation.builder()
                    .id(operationId)
                    .trainId(adhocTrainId)
                    .trainNumber(request.trainNumber().trim())
                    .trainName(request.trainName().trim())
                    .trainType(request.trainType() != null ? request.trainType().trim() : "SPECIAL")
                    .sourceStationCode(request.sourceStationCode().trim().toUpperCase())
                    .destinationStationCode(request.destinationStationCode().trim().toUpperCase())
                    .currentStationCode(request.sourceStationCode().trim().toUpperCase())
                    .currentPlatformNumber("1")
                    .journeyDate(today)
                    .simulationId(simulationId)
                    .state(TrainLifecycleState.RUNNING)
                    .currentPriority(priority)
                    .scheduledDepartureTime(timetable.departureTime())
                    .scheduledArrivalTime(timetable.arrivalTime())
                    .actualDepartureTime(Instant.now())
                    .delayMinutes(0)
                    .build();
        }

        TrainOperation saved = trainOperationRepository.saveAndFlush(operationToSave);
        scheduleStopRepository.saveAll(timetable.stops());

        TrainRuntimeState runtimeState = TrainRuntimeState.fromOperation(saved);
        runtimeState.setCurrentStationCode(request.sourceStationCode().trim().toUpperCase());
        runtimeState.setCurrentPlatformNumber("1");
        runtimeState.setNextStationCode(catalogStops.get(1).getStationCode());
        runtimeState.setCurrentSectionId(UUID.randomUUID());

        StationCoordinatesHelper.Coordinate c = StationCoordinatesHelper.getCoordinate(request.sourceStationCode());
        runtimeState.setLatitude(c.latitude());
        runtimeState.setLongitude(c.longitude());

        trainRuntimeManager.register(runtimeState);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/{operationId}")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    @Transactional
    public ResponseEntity<Void> removeTrain(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {

        trainRuntimeManager.unregister(operationId);
        scheduleStopRepository.deleteByTrainOperationId(operationId);
        delayEventRepository.deleteByTrainOperationId(operationId);
        trainOperationRepository.deleteById(operationId);

        log.info("Removed train operation {} from simulation {}", operationId, simulationId);
        return ResponseEntity.noContent().build();
    }

    private void ensureSimulationExists(UUID simulationId) {
        if (!simulationRepository.existsById(simulationId)) {
            UUID defaultSimId = UUID.fromString("a0000000-0000-4000-8000-000000000001");
            if (defaultSimId.equals(simulationId)) {
                simulationRepository.save(Simulation.builder()
                        .id(defaultSimId)
                        .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                        .status(SimulationStatus.CREATED)
                        .speedFactor(1.0)
                        .simulationTime(Instant.now())
                        .build());
            } else {
                throw new SimulationDomainException("Simulation not found: " + simulationId);
            }
        }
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
}
