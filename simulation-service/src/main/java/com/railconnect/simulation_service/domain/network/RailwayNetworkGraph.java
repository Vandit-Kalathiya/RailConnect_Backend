package com.railconnect.simulation_service.domain.network;

import com.railconnect.simulation_service.client.dto.ScheduleCatalogDto;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.exception.InvalidRouteException;
import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class RailwayNetworkGraph {

    @Data
    @Builder
    public static class StationNode {
        private String code;
        private String name;
        private String city;
        private Double latitude;
        private Double longitude;
    }

    @Data
    @Builder
    public static class TrackSegment {
        private String id;
        private String fromStationCode;
        private String toStationCode;
        private double distanceKm;
        private double maxSpeedKmh;
        private Direction direction;

        public boolean allowsDirection(String from, String to) {
            if (direction == Direction.BIDIRECTIONAL) {
                return (fromStationCode.equalsIgnoreCase(from) && toStationCode.equalsIgnoreCase(to)) ||
                        (fromStationCode.equalsIgnoreCase(to) && toStationCode.equalsIgnoreCase(from));
            } else if (direction == Direction.UP) {
                return fromStationCode.equalsIgnoreCase(from) && toStationCode.equalsIgnoreCase(to);
            } else {
                return toStationCode.equalsIgnoreCase(from) && fromStationCode.equalsIgnoreCase(to);
            }
        }
    }

    private final Map<String, StationNode> stations = new ConcurrentHashMap<>();
    private final Map<String, List<TrackSegment>> adjacencyList = new ConcurrentHashMap<>();
    private final Map<String, TrackSegment> trackSegments = new ConcurrentHashMap<>();

    public static RailwayNetworkGraph buildFromCatalog(List<StationCatalogDto> stationList, List<TrainCatalogDto> trainList) {
        RailwayNetworkGraph graph = new RailwayNetworkGraph();
        if (stationList != null) {
            for (StationCatalogDto s : stationList) {
                StationCoordinatesHelper.Coordinate coord = StationCoordinatesHelper.getCoordinate(s.getCode());
                graph.addStation(StationNode.builder()
                        .code(s.getCode().toUpperCase())
                        .name(s.getName())
                        .city(s.getCity())
                        .latitude(coord.latitude())
                        .longitude(coord.longitude())
                        .build());
            }
        }

        if (trainList != null) {
            for (TrainCatalogDto train : trainList) {
                List<ScheduleCatalogDto> schedules = train.getSchedules();
                if (schedules != null && schedules.size() > 1) {
                    for (int i = 0; i < schedules.size() - 1; i++) {
                        ScheduleCatalogDto from = schedules.get(i);
                        ScheduleCatalogDto to = schedules.get(i + 1);
                        double dist = Math.max(20.0, to.getDistanceKm() - from.getDistanceKm());
                        String segmentId = from.getStationCode() + "-" + to.getStationCode();
                        graph.addTrackSegment(TrackSegment.builder()
                                .id(segmentId)
                                .fromStationCode(from.getStationCode().toUpperCase())
                                .toStationCode(to.getStationCode().toUpperCase())
                                .distanceKm(dist)
                                .maxSpeedKmh(130.0)
                                .direction(Direction.BIDIRECTIONAL)
                                .build());
                    }
                }
            }
        }
        return graph;
    }

    public void addStation(StationNode station) {
        if (station != null && station.getCode() != null) {
            String code = station.getCode().toUpperCase();
            stations.put(code, station);
            adjacencyList.computeIfAbsent(code, k -> new ArrayList<>());
        }
    }

    public void addTrackSegment(TrackSegment segment) {
        if (segment == null || segment.getId() == null) return;
        trackSegments.put(segment.getId(), segment);

        String from = segment.getFromStationCode().toUpperCase();
        String to = segment.getToStationCode().toUpperCase();

        stations.computeIfAbsent(from, k -> {
            StationCoordinatesHelper.Coordinate c = StationCoordinatesHelper.getCoordinate(k);
            return StationNode.builder().code(k).name(k).latitude(c.latitude()).longitude(c.longitude()).build();
        });
        stations.computeIfAbsent(to, k -> {
            StationCoordinatesHelper.Coordinate c = StationCoordinatesHelper.getCoordinate(k);
            return StationNode.builder().code(k).name(k).latitude(c.latitude()).longitude(c.longitude()).build();
        });

        adjacencyList.computeIfAbsent(from, k -> new ArrayList<>()).add(segment);
        adjacencyList.computeIfAbsent(to, k -> new ArrayList<>()).add(segment);
    }

    public List<TrackSegment> shortestPath(String fromCode, String toCode) {
        if (fromCode == null || toCode == null) {
            throw new IllegalArgumentException("Source and destination codes must not be null");
        }
        String from = fromCode.toUpperCase();
        String to = toCode.toUpperCase();

        if (from.equals(to)) {
            return Collections.emptyList();
        }

        // If direct connecting segment exists, return it immediately
        List<TrackSegment> outgoing = adjacencyList.getOrDefault(from, Collections.emptyList());
        for (TrackSegment segment : outgoing) {
            if (segment.allowsDirection(from, to)) {
                return List.of(segment);
            }
        }

        // Dijkstra shortest path
        Map<String, Double> distances = new HashMap<>();
        Map<String, TrackSegment> previousSection = new HashMap<>();
        Map<String, String> previousStation = new HashMap<>();
        Set<String> visited = new HashSet<>();

        PriorityQueue<StationDistance> pq = new PriorityQueue<>(Comparator.comparingDouble(StationDistance::distance));

        distances.put(from, 0.0);
        pq.add(new StationDistance(from, 0.0));

        while (!pq.isEmpty()) {
            StationDistance current = pq.poll();
            String currCode = current.stationCode();

            if (visited.contains(currCode)) continue;
            visited.add(currCode);

            if (currCode.equals(to)) break;

            List<TrackSegment> links = adjacencyList.getOrDefault(currCode, Collections.emptyList());
            for (TrackSegment segment : links) {
                String neighbor = segment.getFromStationCode().equalsIgnoreCase(currCode)
                        ? segment.getToStationCode().toUpperCase()
                        : segment.getFromStationCode().toUpperCase();

                if (visited.contains(neighbor)) continue;

                double newDist = distances.get(currCode) + segment.getDistanceKm();
                if (newDist < distances.getOrDefault(neighbor, Double.MAX_VALUE)) {
                    distances.put(neighbor, newDist);
                    previousSection.put(neighbor, segment);
                    previousStation.put(neighbor, currCode);
                    pq.add(new StationDistance(neighbor, newDist));
                }
            }
        }

        if (!previousSection.containsKey(to)) {
            // Fallback: create virtual direct connection
            TrackSegment fallbackSegment = TrackSegment.builder()
                    .id(from + "-" + to)
                    .fromStationCode(from)
                    .toStationCode(to)
                    .distanceKm(150.0)
                    .maxSpeedKmh(130.0)
                    .direction(Direction.BIDIRECTIONAL)
                    .build();
            return List.of(fallbackSegment);
        }

        List<TrackSegment> path = new ArrayList<>();
        String curr = to;
        while (!curr.equals(from)) {
            TrackSegment sec = previousSection.get(curr);
            if (sec == null) break;
            path.add(sec);
            curr = previousStation.get(curr);
        }
        Collections.reverse(path);
        return path;
    }

    public StationNode getStation(String code) {
        return code != null ? stations.get(code.toUpperCase()) : null;
    }

    public Set<String> getAllStationCodes() {
        return Collections.unmodifiableSet(stations.keySet());
    }

    private record StationDistance(String stationCode, double distance) {}
}
