package com.railconnect.simulation_service.domain.train;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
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
@Table(name = "schedule_stops")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScheduleStop {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "train_operation_id", nullable = false)
    private UUID trainOperationId;

    @Column(name = "station_code", length = 10)
    private String stationCode;

    @Column(name = "station_name", length = 150)
    private String stationName;

    @Column(name = "platform_number", length = 10)
    private String platformNumber;

    @Column(name = "station_id")
    private UUID stationId;

    @Column(name = "platform_id")
    private UUID platformId;

    @Column(name = "stop_sequence", nullable = false)
    private int stopSequence;

    @Column(name = "scheduled_arrival")
    private Instant scheduledArrival;

    @Column(name = "scheduled_departure")
    private Instant scheduledDeparture;

    @Column(name = "dwell_duration_seconds", nullable = false)
    @Builder.Default
    private int dwellDurationSeconds = 0;

    @Column(name = "distance_km", nullable = false)
    @Builder.Default
    private int distanceKm = 0;

    @Column(name = "day_number", nullable = false)
    @Builder.Default
    private int dayNumber = 1;

    @Column(name = "is_source", nullable = false)
    @Builder.Default
    private boolean isSource = false;

    @Column(name = "is_destination", nullable = false)
    @Builder.Default
    private boolean isDestination = false;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ScheduleStop that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
