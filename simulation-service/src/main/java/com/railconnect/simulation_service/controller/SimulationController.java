package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.controller.dto.CreateSimulationRequest;
import com.railconnect.simulation_service.controller.dto.GenerateTrainsRequest;
import com.railconnect.simulation_service.controller.dto.SetSpeedRequest;
import com.railconnect.simulation_service.controller.dto.StartSimulationRequest;
import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.scheduling.generator.GenerationMode;
import com.railconnect.simulation_service.scheduling.generator.TrainGenerationService;
import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.engine.SimulationEngine;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations")
@RequiredArgsConstructor
public class SimulationController {

    private static final UUID DEFAULT_SIMULATION_ID = UUID.fromString("a0000000-0000-4000-8000-000000000001");

    private final SimulationRepository simulationRepository;
    private final SimulationEngine simulationEngine;
    private final SimulationClock simulationClock;
    private final TrainGenerationService trainGenerationService;

    @PostMapping
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> createSimulation(@Valid @RequestBody CreateSimulationRequest request) {
        Simulation sim = Simulation.builder()
                .id(UUID.randomUUID())
                .name(request.name())
                .status(SimulationStatus.CREATED)
                .clockMode(request.clockMode() != null ? request.clockMode() : ClockMode.REAL_TIME)
                .speedFactor(request.speedFactor() != null ? request.speedFactor() : 1.0)
                .seed(request.seed() != null ? request.seed() : 42L)
                .simulationTime(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(simulationRepository.save(sim));
    }

    @GetMapping
    public ResponseEntity<List<Simulation>> listSimulations() {
        return ResponseEntity.ok(simulationRepository.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Simulation> getSimulation(@PathVariable UUID id) {
        return simulationRepository.findById(id)
                .or(() -> {
                    if (DEFAULT_SIMULATION_ID.equals(id)) {
                        Simulation defaultSim = Simulation.builder()
                                .id(DEFAULT_SIMULATION_ID)
                                .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                                .status(SimulationStatus.CREATED)
                                .clockMode(ClockMode.REAL_TIME)
                                .speedFactor(1.0)
                                .seed(42L)
                                .simulationTime(Instant.now())
                                .build();
                        return java.util.Optional.of(simulationRepository.save(defaultSim));
                    }
                    return java.util.Optional.empty();
                })
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new SimulationDomainException("Simulation not found: " + id));
    }

    @PostMapping("/{id}/start")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> startSimulation(
            @PathVariable UUID id,
            @RequestBody(required = false) StartSimulationRequest request) {
        Simulation sim = simulationRepository.findById(id)
                .or(() -> {
                    if (DEFAULT_SIMULATION_ID.equals(id)) {
                        Simulation defaultSim = Simulation.builder()
                                .id(DEFAULT_SIMULATION_ID)
                                .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                                .status(SimulationStatus.CREATED)
                                .clockMode(ClockMode.REAL_TIME)
                                .speedFactor(1.0)
                                .seed(42L)
                                .simulationTime(Instant.now())
                                .build();
                        return java.util.Optional.of(simulationRepository.save(defaultSim));
                    }
                    return java.util.Optional.empty();
                })
                .orElseThrow(() -> new SimulationDomainException("Simulation not found: " + id));

        Instant startTime = (request != null && request.startTime() != null) ? request.startTime() : Instant.now();
        double speed = (request != null && request.speedFactor() != null) ? request.speedFactor() : sim.getSpeedFactor();

        simulationEngine.startSimulation(id, startTime, speed);
        return ResponseEntity.ok(simulationRepository.findById(id).orElse(sim));
    }

    @PostMapping("/{id}/pause")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> pauseSimulation(@PathVariable UUID id) {
        simulationEngine.pauseSimulation();
        return ResponseEntity.ok(simulationRepository.findById(id).orElseThrow());
    }

    @PostMapping("/{id}/resume")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> resumeSimulation(@PathVariable UUID id) {
        simulationEngine.resumeSimulation();
        return ResponseEntity.ok(simulationRepository.findById(id).orElseThrow());
    }

    @PostMapping("/{id}/stop")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> stopSimulation(@PathVariable UUID id) {
        simulationEngine.stopSimulation();
        return ResponseEntity.ok(simulationRepository.findById(id).orElseThrow());
    }

    @PostMapping("/{id}/speed")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Simulation> setSpeed(
            @PathVariable UUID id,
            @Valid @RequestBody SetSpeedRequest request) {
        simulationEngine.setSpeed(request.speedFactor());
        return ResponseEntity.ok(simulationRepository.findById(id).orElseThrow());
    }

    @PostMapping("/{id}/generate")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<GenerationRun> generateTrains(
            @PathVariable UUID id,
            @Valid @RequestBody GenerateTrainsRequest request) {
        if (!simulationRepository.existsById(id)) {
            if (DEFAULT_SIMULATION_ID.equals(id)) {
                simulationRepository.save(Simulation.builder()
                        .id(DEFAULT_SIMULATION_ID)
                        .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                        .status(SimulationStatus.CREATED)
                        .clockMode(ClockMode.REAL_TIME)
                        .speedFactor(1.0)
                        .seed(request.seed() != null ? request.seed() : 42L)
                        .simulationTime(Instant.now())
                        .build());
            } else {
                throw new SimulationDomainException("Simulation not found: " + id);
            }
        }

        GenerationMode mode = request.mode() != null ? request.mode() : GenerationMode.ON;
        long seed = request.seed() != null ? request.seed() : 42L;

        GenerationRun run = trainGenerationService.runGeneration(id, request.horizonDays(), mode, seed);
        return ResponseEntity.ok(run);
    }
}
