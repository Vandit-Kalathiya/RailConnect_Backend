package com.railconnect.simulation_service.scheduling.generator;

import com.railconnect.simulation_service.domain.exception.InvalidRouteException;
import com.railconnect.simulation_service.domain.network.RailwayNetworkGraph;
import com.railconnect.simulation_service.domain.network.RailwayNetworkGraph.TrackSegment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class RouteGenerator {

    public Route resolveRoute(CandidateOperation candidate, RailwayNetworkGraph network) {
        if (candidate == null || network == null) {
            throw new IllegalArgumentException("Candidate and network graph must not be null");
        }

        String sourceCode = candidate.train().getSourceStationCode();
        String destinationCode = candidate.train().getDestinationStationCode();

        List<TrackSegment> sections = network.shortestPath(sourceCode, destinationCode);
        if (sections.isEmpty()) {
            throw new InvalidRouteException(String.format("No route available between %s and %s for train %s",
                    sourceCode, destinationCode, candidate.train().getTrainNumber()));
        }

        List<Leg> legs = new ArrayList<>(sections.size());
        String currentCode = sourceCode;

        for (int i = 0; i < sections.size(); i++) {
            TrackSegment section = sections.get(i);
            String nextCode = section.getFromStationCode().equalsIgnoreCase(currentCode)
                    ? section.getToStationCode()
                    : section.getFromStationCode();

            boolean isTerminus = (i == sections.size() - 1);

            legs.add(new Leg(
                    currentCode,
                    nextCode,
                    section.getId(),
                    section.getDistanceKm(),
                    section.getMaxSpeedKmh(),
                    isTerminus
            ));

            currentCode = nextCode;
        }

        return new Route(sourceCode, destinationCode, candidate.baseDepartureTime(), legs);
    }
}
