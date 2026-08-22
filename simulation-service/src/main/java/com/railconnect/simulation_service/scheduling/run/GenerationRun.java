package com.railconnect.simulation_service.scheduling.run;

import com.railconnect.simulation_service.scheduling.generator.GenerationMode;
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
@Table(name = "generation_runs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GenerationRun {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "simulation_id", nullable = false)
    private UUID simulationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    @Builder.Default
    private GenerationMode mode = GenerationMode.ON;

    @Column(name = "seed", nullable = false)
    @Builder.Default
    private long seed = 42L;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private GenerationRunStatus status = GenerationRunStatus.STARTED;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time")
    private Instant endTime;

    @Column(name = "generated_count", nullable = false)
    @Builder.Default
    private int generatedCount = 0;

    @Column(name = "skipped_count", nullable = false)
    @Builder.Default
    private int skippedCount = 0;

    @Column(name = "rejected_count", nullable = false)
    @Builder.Default
    private int rejectedCount = 0;

    @Column(name = "failed_count", nullable = false)
    @Builder.Default
    private int failedCount = 0;

    @Column(name = "summary_message", length = 1000)
    private String summaryMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static GenerationRun start(UUID simulationId, GenerationMode mode, long seed) {
        return GenerationRun.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .mode(mode)
                .seed(seed)
                .status(GenerationRunStatus.STARTED)
                .startTime(Instant.now())
                .build();
    }

    public void incrementGenerated() {
        this.generatedCount++;
    }

    public void incrementSkipped() {
        this.skippedCount++;
    }

    public void incrementRejected() {
        this.rejectedCount++;
    }

    public void incrementFailed() {
        this.failedCount++;
    }

    public GenerationRun complete(String summary) {
        this.status = GenerationRunStatus.COMPLETED;
        this.endTime = Instant.now();
        this.summaryMessage = summary;
        return this;
    }

    public GenerationRun fail(String error) {
        this.status = GenerationRunStatus.FAILED;
        this.endTime = Instant.now();
        this.summaryMessage = error;
        return this;
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (startTime == null) {
            startTime = Instant.now();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GenerationRun that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
