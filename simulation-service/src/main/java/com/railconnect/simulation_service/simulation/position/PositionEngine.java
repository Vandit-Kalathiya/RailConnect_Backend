package com.railconnect.simulation_service.simulation.position;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class PositionEngine {

    private final MasterCatalogService masterCatalogService;

    public void advance(TrainRuntimeState state, Instant now) {
        if (state == null || now == null) {
            return;
        }

        if (state.getState() != TrainLifecycleState.RUNNING &&
            state.getState() != TrainLifecycleState.APPROACHING_STATION &&
            state.getState() != TrainLifecycleState.DELAYED) {
            state.setLastTickTime(now);
            return;
        }

        Instant lastTick = state.getLastTickTime() != null ? state.getLastTickTime() : now;
        double elapsedSeconds = Math.max(0.0, Duration.between(lastTick, now).toMillis() / 1000.0);
        if (elapsedSeconds <= 0.0) {
            return;
        }

        double maxSpeedKmh = 130.0;
        double distanceKm = 150.0; // standard segment length

        SpeedProfile profile = new SpeedProfile(maxSpeedKmh);
        double speedKmh = profile.speedAt(state.getPercentThroughSection());

        double distanceCoveredKm = speedKmh * (elapsedSeconds / 3600.0);
        double deltaPercent = distanceCoveredKm / Math.max(0.1, distanceKm);
        double newPercent = Math.min(1.0, state.getPercentThroughSection() + deltaPercent);

        String currStn = state.getCurrentStationCode();
        String nextStn = state.getNextStationCode() != null ? state.getNextStationCode() : state.getDestinationStationCode();

        com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.Coordinate c1 =
                com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.getCoordinate(currStn);
        com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.Coordinate c2 =
                com.railconnect.simulation_service.domain.network.StationCoordinatesHelper.getCoordinate(nextStn);

        double lat = c1.latitude() + (c2.latitude() - c1.latitude()) * newPercent;
        double lon = c1.longitude() + (c2.longitude() - c1.longitude()) * newPercent;

        state.updatePosition(speedKmh, newPercent, lat, lon, now);

        if (newPercent >= 0.90 && state.getState() == TrainLifecycleState.RUNNING) {
            state.setState(TrainLifecycleState.APPROACHING_STATION);
        }
    }

    public boolean hasArrivedAtNextStation(TrainRuntimeState state) {
        return state != null && state.getPercentThroughSection() >= 1.0;
    }
}
