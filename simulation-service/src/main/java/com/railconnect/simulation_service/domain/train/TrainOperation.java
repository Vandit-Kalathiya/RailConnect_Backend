package com.railconnect.simulation_service.domain.train;

import com.railconnect.simulation_service.domain.exception.IllegalStateTransitionException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "train_operations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrainOperation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "train_id", nullable = false, length = 50)
    private String trainId;

    @Column(name = "train_number", nullable = false, length = 20)
    private String trainNumber;

    @Column(name = "train_name", length = 150)
    private String trainName;

    @Column(name = "train_type", length = 50)
    private String trainType;

    @Column(name = "source_station_code", length = 10)
    private String sourceStationCode;

    @Column(name = "destination_station_code", length = 10)
    private String destinationStationCode;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Column(name = "simulation_id", nullable = false)
    private UUID simulationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 30)
    @Builder.Default
    private TrainLifecycleState state = TrainLifecycleState.SCHEDULED;

    @Column(name = "current_priority", nullable = false)
    @Builder.Default
    private int currentPriority = 3;

    @Column(name = "scheduled_departure_time")
    private Instant scheduledDepartureTime;

    @Column(name = "scheduled_arrival_time")
    private Instant scheduledArrivalTime;

    @Column(name = "actual_departure_time")
    private Instant actualDepartureTime;

    @Column(name = "actual_arrival_time")
    private Instant actualArrivalTime;

    @Column(name = "current_station_code", length = 10)
    private String currentStationCode;

    @Column(name = "current_platform_number", length = 10)
    private String currentPlatformNumber;

    @Column(name = "current_station_id")
    private UUID currentStationId;

    @Column(name = "current_track_section_id")
    private UUID currentTrackSectionId;

    @Column(name = "current_platform_id")
    private UUID currentPlatformId;

    @Column(name = "delay_minutes", nullable = false)
    @Builder.Default
    private int delayMinutes = 0;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private long version = 0L;

    public void transitionTo(TrainLifecycleState next) {
        if (!state.canTransitionTo(next)) {
            throw new IllegalStateTransitionException(state, next);
        }
        this.state = next;
    }

    public void applyDelay(int additionalMinutes) {
        if (additionalMinutes < 0) {
            throw new IllegalArgumentException("Delay increment cannot be negative");
        }
        this.delayMinutes += additionalMinutes;
        if (this.delayMinutes > 0 && (state == TrainLifecycleState.RUNNING || state == TrainLifecycleState.DWELLING || state == TrainLifecycleState.APPROACHING_STATION)) {
            transitionTo(TrainLifecycleState.DELAYED);
        }
    }

    public void recordDeparture(Instant departureTime) {
        this.actualDepartureTime = departureTime;
        if (state == TrainLifecycleState.BOARDING || state == TrainLifecycleState.DWELLING) {
            transitionTo(TrainLifecycleState.DEPARTED);
        }
    }

    public void recordArrival(Instant arrivalTime) {
        this.actualArrivalTime = arrivalTime;
        if (state == TrainLifecycleState.APPROACHING_STATION) {
            transitionTo(TrainLifecycleState.ARRIVED);
        } else if (state == TrainLifecycleState.RUNNING) {
            transitionTo(TrainLifecycleState.ARRIVED_DESTINATION);
        }
    }

    public void updatePriority(int newPriority) {
        if (newPriority < 1 || newPriority > 6) {
            throw new IllegalArgumentException("Priority must be between 1 (highest) and 6 (lowest)");
        }
        this.currentPriority = newPriority;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TrainOperation that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
