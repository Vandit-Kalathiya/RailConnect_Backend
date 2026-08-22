package com.railconnect.simulation_service.simulation.delay;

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

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "delay_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DelayEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "simulation_id", nullable = false)
    private UUID simulationId;

    @Column(name = "train_operation_id", nullable = false)
    private UUID trainOperationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "cause", nullable = false, length = 50)
    private DelayCause cause;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "delay_minutes", nullable = false)
    private int delayMinutes;

    @Column(name = "affected_section_id")
    private UUID affectedSectionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    @Builder.Default
    private DelaySeverity severity = DelaySeverity.LOW;

    @Column(name = "parent_delay_id")
    private UUID parentDelayId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static DelayEvent createPrimary(UUID simulationId, UUID trainOpId, DelayCause cause, Instant startTime, int minutes, UUID sectionId, DelaySeverity severity) {
        return DelayEvent.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .trainOperationId(trainOpId)
                .cause(cause)
                .startTime(startTime)
                .delayMinutes(minutes)
                .affectedSectionId(sectionId)
                .severity(severity)
                .build();
    }

    public static DelayEvent createCascaded(DelayEvent parent, UUID affectedTrainOpId, int inheritedMinutes) {
        return DelayEvent.builder()
                .id(UUID.randomUUID())
                .simulationId(parent.getSimulationId())
                .trainOperationId(affectedTrainOpId)
                .cause(DelayCause.CASCADED)
                .startTime(Instant.now())
                .delayMinutes(inheritedMinutes)
                .affectedSectionId(parent.getAffectedSectionId())
                .severity(parent.getSeverity())
                .parentDelayId(parent.getId())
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
        if (!(o instanceof DelayEvent that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
