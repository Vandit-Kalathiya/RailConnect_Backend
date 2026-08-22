package com.railconnect.simulation_service.domain.network;

import com.railconnect.simulation_service.domain.network.RailwayNetworkGraph.StationNode;
import com.railconnect.simulation_service.domain.network.RailwayNetworkGraph.TrackSegment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RailwayNetworkGraphTest {

    private RailwayNetworkGraph graph;

    @BeforeEach
    void setUp() {
        graph = new RailwayNetworkGraph();

        graph.addStation(StationNode.builder().code("ADI").name("Ahmedabad Junction").city("Ahmedabad").build());
        graph.addStation(StationNode.builder().code("BRC").name("Vadodara Junction").city("Vadodara").build());
        graph.addStation(StationNode.builder().code("ST").name("Surat").city("Surat").build());
        graph.addStation(StationNode.builder().code("MMCT").name("Mumbai Central").city("Mumbai").build());

        graph.addTrackSegment(TrackSegment.builder()
                .id("ADI-BRC")
                .fromStationCode("ADI")
                .toStationCode("BRC")
                .distanceKm(100.0)
                .maxSpeedKmh(130.0)
                .direction(Direction.BIDIRECTIONAL)
                .build());

        graph.addTrackSegment(TrackSegment.builder()
                .id("BRC-ST")
                .fromStationCode("BRC")
                .toStationCode("ST")
                .distanceKm(130.0)
                .maxSpeedKmh(130.0)
                .direction(Direction.BIDIRECTIONAL)
                .build());

        graph.addTrackSegment(TrackSegment.builder()
                .id("ST-MMCT")
                .fromStationCode("ST")
                .toStationCode("MMCT")
                .distanceKm(263.0)
                .maxSpeedKmh(130.0)
                .direction(Direction.BIDIRECTIONAL)
                .build());
    }

    @Test
    @DisplayName("Shortest path calculation finds optimal path across connected stations")
    void shortestPathFindsCorrectRoute() {
        List<TrackSegment> path = graph.shortestPath("ADI", "MMCT");

        assertEquals(3, path.size());
        assertEquals("ADI-BRC", path.get(0).getId());
        assertEquals("BRC-ST", path.get(1).getId());
        assertEquals("ST-MMCT", path.get(2).getId());
    }

    @Test
    @DisplayName("Shortest path to same station returns empty path")
    void shortestPathToSameStation() {
        List<TrackSegment> path = graph.shortestPath("ADI", "ADI");
        assertTrue(path.isEmpty());
    }

    @Test
    @DisplayName("Get station node by code")
    void getStationByCode() {
        StationNode node = graph.getStation("ADI");
        assertNotNull(node);
        assertEquals("Ahmedabad Junction", node.getName());
    }
}
