package com.railconnect.simulation_service.dispatch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "dispatch_decisions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DispatchDecision {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "simulation_id", nullable = false)
    private UUID simulationId;

    @Column(name = "train_operation_id", nullable = false)
    private UUID trainOperationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 40)
    private DispatchActionType actionType;

    @Column(name = "hold_duration_seconds")
    private Integer holdDurationSeconds;

    @Column(name = "assigned_platform_id")
    private UUID assignedPlatformId;

    @Column(name = "new_priority")
    private Integer newPriority;

    @Column(name = "rationale", length = 500)
    private String rationale;

    @Column(name = "actor", nullable = false, length = 50)
    @Builder.Default
    private String actor = "DISPATCHER";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static DispatchDecision hold(UUID simulationId, UUID trainOpId, Duration duration, String rationale) {
        return DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .trainOperationId(trainOpId)
                .actionType(DispatchActionType.HOLD)
                .holdDurationSeconds(duration != null ? (int) duration.toSeconds() : 300)
                .rationale(rationale)
                .build();
    }

    public static DispatchDecision proceed(UUID simulationId, UUID trainOpId, String rationale) {
        return DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .trainOperationId(trainOpId)
                .actionType(DispatchActionType.PROCEED)
                .rationale(rationale)
                .build();
    }

    public static DispatchDecision sideline(UUID simulationId, UUID trainOpId, String rationale) {
        return DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .trainOperationId(trainOpId)
                .actionType(DispatchActionType.SIDELINE)
                .rationale(rationale)
                .build();
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DispatchDecision that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
