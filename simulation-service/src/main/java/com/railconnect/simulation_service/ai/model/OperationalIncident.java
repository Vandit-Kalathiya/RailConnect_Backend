package com.railconnect.simulation_service.ai.model;

import com.railconnect.simulation_service.simulation.delay.DelayCause;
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
@Table(name = "operational_incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OperationalIncident {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "simulation_id")
    private UUID simulationId;

    @Column(name = "summary", nullable = false, length = 500)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "cause", nullable = false, length = 50)
    private DelayCause cause;

    @Column(name = "section_code", length = 50)
    private String sectionCode;

    @Column(name = "station_code", length = 50)
    private String stationCode;

    @Column(name = "resolution_applied", nullable = false, length = 100)
    private String resolutionApplied;

    @Column(name = "delay_recovered_minutes", nullable = false)
    @Builder.Default
    private int delayRecoveredMinutes = 0;

    @Column(name = "effectiveness_score", nullable = false)
    @Builder.Default
    private double effectivenessScore = 1.0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OperationalIncident that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
