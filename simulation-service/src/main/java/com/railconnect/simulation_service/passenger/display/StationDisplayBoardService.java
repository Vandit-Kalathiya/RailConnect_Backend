package com.railconnect.simulation_service.passenger.display;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StationDisplayBoardService {

    private final MasterCatalogService masterCatalogService;
    private final ScheduleStopRepository scheduleStopRepository;
    private final TrainOperationRepository trainOperationRepository;
    private final TrainRuntimeManager trainRuntimeManager;
    private final SimulationClock simulationClock;

    public StationDisplayBoard getDisplayBoard(String stationCode) {
        String code = stationCode != null ? stationCode.toUpperCase() : "NDLS";
        StationCatalogDto station = masterCatalogService.getStationByCode(code);
        String stationName = station != null ? station.getName() : code;
        UUID stationId = UUID.nameUUIDFromBytes(code.getBytes());

        Instant now = simulationClock.getSimulationTime();
        List<ScheduleStop> stops = scheduleStopRepository.findByStationCode(code);
        if (stops.isEmpty()) {
            stops = scheduleStopRepository.findAll();
        }

        List<StationBoardItem> arrivals = new ArrayList<>();
        List<StationBoardItem> departures = new ArrayList<>();

        for (ScheduleStop stop : stops) {
            Optional<TrainOperation> opOpt = trainOperationRepository.findById(stop.getTrainOperationId());
            if (opOpt.isEmpty()) continue;

            TrainOperation op = opOpt.get();
            TrainCatalogDto train = masterCatalogService.getTrainByNumber(op.getTrainNumber());
            TrainRuntimeState runtime = trainRuntimeManager.get(op.getId());

            int delay = (runtime != null) ? runtime.getDelayMinutes() : op.getDelayMinutes();
            String trainName = op.getTrainName() != null ? op.getTrainName() : (train != null ? train.getTrainName() : op.getTrainNumber());
            String origin = op.getSourceStationCode() != null ? op.getSourceStationCode() : "NDLS";
            String destination = op.getDestinationStationCode() != null ? op.getDestinationStationCode() : "BCT";
            String platformNum = stop.getPlatformNumber() != null ? stop.getPlatformNumber() : "1";

            // Process Arrival (if not origin station)
            if (!stop.isSource() && stop.getScheduledArrival() != null) {
                Instant estimatedArrival = stop.getScheduledArrival().plus(Duration.ofMinutes(delay));
                String status = determineArrivalStatus(op.getState(), delay, now, estimatedArrival);

                arrivals.add(new StationBoardItem(
                        op.getId(),
                        op.getTrainNumber(),
                        trainName,
                        code,
                        origin,
                        destination,
                        stop.getScheduledArrival(),
                        estimatedArrival,
                        delay,
                        platformNum,
                        status,
                        false
                ));
            }

            // Process Departure (if not destination station)
            if (!stop.isDestination() && stop.getScheduledDeparture() != null) {
                Instant estimatedDeparture = stop.getScheduledDeparture().plus(Duration.ofMinutes(delay));
                String status = determineDepartureStatus(op.getState(), delay, now, estimatedDeparture);

                departures.add(new StationBoardItem(
                        op.getId(),
                        op.getTrainNumber(),
                        trainName,
                        code,
                        origin,
                        destination,
                        stop.getScheduledDeparture(),
                        estimatedDeparture,
                        delay,
                        platformNum,
                        status,
                        true
                ));
            }
        }

        arrivals.sort(Comparator.comparing(StationBoardItem::estimatedTime));
        departures.sort(Comparator.comparing(StationBoardItem::estimatedTime));

        return new StationDisplayBoard(stationId, code, stationName, now, arrivals, departures);
    }

    private String determineArrivalStatus(TrainLifecycleState state, int delay, Instant now, Instant est) {
        if (state == TrainLifecycleState.CANCELLED) return "CANCELLED";
        if (state == TrainLifecycleState.ARRIVED || state == TrainLifecycleState.DWELLING) return "ARRIVED";
        if (state == TrainLifecycleState.APPROACHING_STATION) return "APPROACHING";
        if (delay > 5) return "DELAYED";
        return "ON_TIME";
    }

    private String determineDepartureStatus(TrainLifecycleState state, int delay, Instant now, Instant est) {
        if (state == TrainLifecycleState.CANCELLED) return "CANCELLED";
        if (state == TrainLifecycleState.BOARDING || state == TrainLifecycleState.READY) return "BOARDING";
        if (state == TrainLifecycleState.DEPARTED) return "DEPARTED";
        if (delay > 5) return "DELAYED";
        return "ON_TIME";
    }
}
