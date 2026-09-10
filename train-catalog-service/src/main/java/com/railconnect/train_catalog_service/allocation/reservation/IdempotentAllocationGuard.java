package com.railconnect.train_catalog_service.allocation.reservation;

import com.railconnect.train_catalog_service.allocation.domain.AllocationExplanation;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.AllocationStatus;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerExplanation;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationAssignmentEntity;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationEntity;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Component
public class IdempotentAllocationGuard {

    private final SeatAllocationRepository allocationRepository;

    public IdempotentAllocationGuard(SeatAllocationRepository allocationRepository) {
        this.allocationRepository = allocationRepository;
    }

    @Transactional(readOnly = true)
    public Optional<SeatAllocationResult> existingResultFor(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }

        Optional<SeatAllocationEntity> entityOpt = allocationRepository.findByIdempotencyKey(idempotencyKey);
        return entityOpt.map(this::mapToResult);
    }

    public SeatAllocationResult mapToResult(SeatAllocationEntity entity) {
        List<PassengerAllocationAssignment> assignments = new ArrayList<>();
        List<PassengerExplanation> explanations = new ArrayList<>();

        if (entity.getAssignments() != null) {
            for (SeatAllocationAssignmentEntity a : entity.getAssignments()) {
                PassengerAllocationAssignment assignment = new PassengerAllocationAssignment(
                    a.getId(),
                    a.getPassengerId(),
                    a.getSeatId(),
                    a.getCoachNumber(),
                    a.getSeatNumber(),
                    a.getBerthType(),
                    a.getBerthType(),
                    a.getFromSegmentIndex(),
                    a.getToSegmentIndexExclusive(),
                    a.getStatus(),
                    a.getQueuePosition(),
                    100.0,
                    Collections.emptyMap()
                );
                assignments.add(assignment);

                PassengerExplanation exp = new PassengerExplanation(
                    a.getPassengerId(),
                    a.getCoachNumber() != null ? (a.getCoachNumber() + "-" + a.getSeatNumber()) : "QUEUE",
                    100.0,
                    AllocationQuality.valueOf(entity.getQuality()),
                    List.of("Idempotent replay of previously confirmed allocation"),
                    Collections.emptyList(),
                    a.getStatus()
                );
                explanations.add(exp);
            }
        }

        AllocationExplanation overallExp = new AllocationExplanation(
            explanations,
            AllocationQuality.valueOf(entity.getQuality()),
            100.0,
            List.of("Replayed existing allocation"),
            Collections.emptyList()
        );

        return SeatAllocationResult.success(
            entity.getId(),
            entity.getRequestId(),
            entity.getTrainOperationId(),
            AllocationStatus.valueOf(entity.getStatus()),
            AllocationQuality.valueOf(entity.getQuality()),
            entity.getHoldReference(),
            entity.getExpiresAt(),
            assignments,
            overallExp,
            entity.getStrategyUsed()
        );
    }
}
