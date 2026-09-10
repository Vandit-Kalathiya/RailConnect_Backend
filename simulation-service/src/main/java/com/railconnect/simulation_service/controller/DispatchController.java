package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.controller.dto.InjectDelayRequest;
import com.railconnect.simulation_service.controller.dto.ManualHoldRequest;
import com.railconnect.simulation_service.controller.dto.ManualPlatformRequest;
import com.railconnect.simulation_service.controller.dto.ManualPriorityRequest;
import com.railconnect.simulation_service.controller.dto.ManualReleaseRequest;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.dispatch.actions.AssignPlatformCommand;
import com.railconnect.simulation_service.dispatch.actions.ChangePriorityCommand;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.dispatch.actions.InjectDelayCommand;
import com.railconnect.simulation_service.dispatch.actions.ReleaseTrainCommand;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/dispatch")
@RequiredArgsConstructor
public class DispatchController {

    private final CommandBus commandBus;
    private final DispatchDecisionRepository dispatchDecisionRepository;

    @PostMapping("/hold")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Void> holdTrain(
            @PathVariable UUID simulationId,
            @Valid @RequestBody ManualHoldRequest request) {
        Duration duration = request.holdDurationSeconds() != null 
                ? Duration.ofSeconds(request.holdDurationSeconds()) 
                : Duration.ofMinutes(5);
        String reason = request.reason() != null ? request.reason() : "Manual hold by operator";
        String actor = request.actor() != null ? request.actor() : "OPERATOR";

        commandBus.dispatch(new HoldTrainCommand(request.trainOperationId(), duration, reason, actor));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/release")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Void> releaseTrain(
            @PathVariable UUID simulationId,
            @Valid @RequestBody ManualReleaseRequest request) {
        String reason = request.reason() != null ? request.reason() : "Manual release by operator";
        String actor = request.actor() != null ? request.actor() : "OPERATOR";

        commandBus.dispatch(new ReleaseTrainCommand(request.trainOperationId(), reason, actor));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/platform")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Void> assignPlatform(
            @PathVariable UUID simulationId,
            @Valid @RequestBody ManualPlatformRequest request) {
        String reason = request.reason() != null ? request.reason() : "Manual platform reassignment";
        String actor = request.actor() != null ? request.actor() : "OPERATOR";

        commandBus.dispatch(new AssignPlatformCommand(request.trainOperationId(), request.platformId(), reason, actor));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/priority")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Void> changePriority(
            @PathVariable UUID simulationId,
            @Valid @RequestBody ManualPriorityRequest request) {
        String reason = request.reason() != null ? request.reason() : "Manual priority adjustment";
        String actor = request.actor() != null ? request.actor() : "OPERATOR";

        commandBus.dispatch(new ChangePriorityCommand(request.trainOperationId(), request.newPriority(), reason, actor));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/delay")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER})
    public ResponseEntity<Void> injectDelay(
            @PathVariable UUID simulationId,
            @Valid @RequestBody InjectDelayRequest request) {
        String cause = request.cause() != null ? request.cause() : "MANUAL_INJECTION";
        String actor = request.actor() != null ? request.actor() : "OPERATOR";

        commandBus.dispatch(new InjectDelayCommand(request.trainOperationId(), request.delayMinutes(), cause, actor));
        return ResponseEntity.ok().build();
    }

    @GetMapping("/decisions")
    public ResponseEntity<List<DispatchDecision>> getDecisions(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(dispatchDecisionRepository.findBySimulationIdOrderByCreatedAtDesc(simulationId));
    }
}
