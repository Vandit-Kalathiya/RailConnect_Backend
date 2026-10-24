package com.railconnect.simulation_service.simulation.state;

import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrainRuntimeState {

    private UUID trainOperationId;
    private String trainNumber;
    private TrainLifecycleState state;
    private UUID currentStationId;
    private UUID nextStationId;
    private UUID currentSectionId;
    private UUID currentPlatformId;
    private double percentThroughSection;
    private double currentSpeedKmh;
    private int delayMinutes;
    private int currentPriority;
    private double latitude;
    private double longitude;
    private Instant scheduledDepartureTime;
    private Instant scheduledArrivalTime;
    private Instant actualDepartureTime;
    private Instant actualArrivalTime;
    private Instant dwellUntil;
    private Instant lastTickTime;
    private int currentStopSequence;
    private String currentStationCode;
    private String nextStationCode;
    private String destinationStationCode;
    private String currentPlatformNumber;

    public static TrainRuntimeState fromOperation(TrainOperation op) {
        return TrainRuntimeState.builder()
                .trainOperationId(op.getId())
                .trainNumber(op.getTrainNumber())
                .state(op.getState())
                .currentStationId(op.getCurrentStationId())
                .currentStationCode(op.getCurrentStationCode())
                .destinationStationCode(op.getDestinationStationCode())
                .currentPlatformNumber(op.getCurrentPlatformNumber())
                .currentSectionId(op.getCurrentTrackSectionId())
                .currentPlatformId(op.getCurrentPlatformId())
                .currentPriority(op.getCurrentPriority())
                .delayMinutes(op.getDelayMinutes())
                .scheduledDepartureTime(op.getScheduledDepartureTime())
                .scheduledArrivalTime(op.getScheduledArrivalTime())
                .actualDepartureTime(op.getActualDepartureTime())
                .actualArrivalTime(op.getActualArrivalTime())
                .percentThroughSection(0.0)
                .currentSpeedKmh(0.0)
                .currentStopSequence(1)
                .lastTickTime(Instant.now())
                .build();
    }

    public void updatePosition(double currentSpeedKmh, double percentThroughSection, double latitude, double longitude, Instant tickTime) {
        this.currentSpeedKmh = currentSpeedKmh;
        this.percentThroughSection = Math.max(0.0, Math.min(1.0, percentThroughSection));
        this.latitude = latitude;
        this.longitude = longitude;
        this.lastTickTime = tickTime;
    }
}
