package com.railconnect.simulation_service.dispatch;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.actions.AssignPlatformCommand;
import com.railconnect.simulation_service.dispatch.actions.ChangePriorityCommand;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.dispatch.actions.InjectDelayCommand;
import com.railconnect.simulation_service.dispatch.actions.ReleaseTrainCommand;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest
@Transactional
@TestPropertySource(locations = "classpath:application-test.properties")
class DispatcherAndCommandBusIntegrationTest {

    @Autowired
    private CommandBus commandBus;

    @Autowired
    private Dispatcher dispatcher;

    @Autowired
    private TrainRuntimeManager trainRuntimeManager;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private TrainOperationRepository trainOperationRepository;

    @Autowired
    private DispatchDecisionRepository dispatchDecisionRepository;

    private Simulation simulation;
    private TrainCatalogDto train1;
    private TrainCatalogDto train2;
    private TrainOperation op1;
    private TrainOperation op2;

    @BeforeEach
    void setUp() {
        simulation = simulationRepository.save(Simulation.builder()
                .id(UUID.randomUUID())
                .name("Dispatch Sim")
                .status(SimulationStatus.RUNNING)
                .clockMode(ClockMode.REAL_TIME)
                .speedFactor(1.0)
                .seed(500L)
                .build());

        UUID train1Id = UUID.randomUUID();
        UUID train2Id = UUID.randomUUID();

        train1 = TrainCatalogDto.builder()
                .id(train1Id.toString())
                .trainNumber("12951")
                .trainName("Rajdhani")
                .trainType("RAJDHANI")
                .sourceStationCode("ADI")
                .destinationStationCode("MMCT")
                .active(true)
                .build();

        train2 = TrainCatalogDto.builder()
                .id(train2Id.toString())
                .trainNumber("59049")
                .trainName("Passenger")
                .trainType("PASSENGER")
                .sourceStationCode("ADI")
                .destinationStationCode("BRC")
                .active(true)
                .build();

        op1 = trainOperationRepository.save(TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId(train1.getId())
                .trainNumber("12951")
                .journeyDate(LocalDate.of(2026, 9, 19))
                .simulationId(simulation.getId())
                .state(TrainLifecycleState.RUNNING)
                .currentPriority(1)
                .build());

        op2 = trainOperationRepository.save(TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId(train2.getId())
                .trainNumber("59049")
                .journeyDate(LocalDate.of(2026, 9, 19))
                .simulationId(simulation.getId())
                .state(TrainLifecycleState.RUNNING)
                .currentPriority(5)
                .build());

        trainRuntimeManager.register(TrainRuntimeState.fromOperation(op1));
        trainRuntimeManager.register(TrainRuntimeState.fromOperation(op2));
    }

    @Test
    @DisplayName("CommandBus processes Hold, Release, Platform, Priority, and Delay mutations")
    void testCommandBusMutations() {
        // 1. Hold Train
        commandBus.dispatch(new HoldTrainCommand(op1.getId(), Duration.ofMinutes(5), "Signal hold", "OPERATOR"));

        TrainOperation heldOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(TrainLifecycleState.HELD, heldOp.getState());
        assertEquals(TrainLifecycleState.HELD, trainRuntimeManager.get(op1.getId()).getState());

        List<DispatchDecision> decisions = dispatchDecisionRepository.findByTrainOperationIdOrderByCreatedAtDesc(op1.getId());
        assertFalse(decisions.isEmpty());
        assertEquals(DispatchActionType.HOLD, decisions.get(0).getActionType());

        // 2. Release Train
        commandBus.dispatch(new ReleaseTrainCommand(op1.getId(), "Signal cleared", "OPERATOR"));
        TrainOperation releasedOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(TrainLifecycleState.RUNNING, releasedOp.getState());
        assertEquals(TrainLifecycleState.RUNNING, trainRuntimeManager.get(op1.getId()).getState());

        // 3. Assign Platform
        UUID platformId = UUID.randomUUID();
        commandBus.dispatch(new AssignPlatformCommand(op1.getId(), platformId, "Platform change", "DISPATCHER"));
        TrainOperation platOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(platformId, platOp.getCurrentPlatformId());

        // 4. Change Priority
        commandBus.dispatch(new ChangePriorityCommand(op1.getId(), 2, "Operational re-rank", "DISPATCHER"));
        TrainOperation prioOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(2, prioOp.getCurrentPriority());

        // 5. Inject Delay
        commandBus.dispatch(new InjectDelayCommand(op1.getId(), 12, "Weather delay", "DISPATCHER"));
        TrainOperation delayedOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(12, delayedOp.getDelayMinutes());
    }

    @Test
    @DisplayName("Dispatcher resolves track overlap conflict by holding lower priority train")
    void testDispatcherResolvesConflictByPriority() {
        Conflict conflict = Conflict.of(
                ConflictType.TRACK_OVERLAP,
                "Section contention at BRC approach",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                train1,
                train2
        );

        dispatcher.resolveSingleConflict(simulation.getId(), conflict);

        // Train 2 (Passenger) should be held
        TrainOperation heldOp = trainOperationRepository.findById(op2.getId()).orElseThrow();
        assertEquals(TrainLifecycleState.HELD, heldOp.getState());

        // Train 1 (Rajdhani) should remain RUNNING
        TrainOperation runningOp = trainOperationRepository.findById(op1.getId()).orElseThrow();
        assertEquals(TrainLifecycleState.RUNNING, runningOp.getState());
    }
}
