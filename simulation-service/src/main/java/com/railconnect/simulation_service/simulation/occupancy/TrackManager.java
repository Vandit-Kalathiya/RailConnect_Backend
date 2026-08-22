package com.railconnect.simulation_service.simulation.occupancy;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TrackManager {

    private final Map<UUID, TrackOccupancyState> sectionStates = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> sectionOccupantTrain = new ConcurrentHashMap<>();

    public boolean isSectionFree(UUID trackSectionId) {
        if (trackSectionId == null) return true;
        TrackOccupancyState state = sectionStates.getOrDefault(trackSectionId, TrackOccupancyState.FREE);
        return state == TrackOccupancyState.FREE || state == TrackOccupancyState.RELEASED;
    }

    public void reserveSection(UUID trackSectionId, UUID trainOperationId) {
        if (trackSectionId != null && trainOperationId != null) {
            sectionStates.put(trackSectionId, TrackOccupancyState.RESERVED);
            sectionOccupantTrain.put(trackSectionId, trainOperationId);
        }
    }

    public void occupySection(UUID trackSectionId, UUID trainOperationId) {
        if (trackSectionId != null && trainOperationId != null) {
            sectionStates.put(trackSectionId, TrackOccupancyState.OCCUPIED);
            sectionOccupantTrain.put(trackSectionId, trainOperationId);
        }
    }

    public void releaseSection(UUID trackSectionId, UUID trainOperationId) {
        if (trackSectionId != null) {
            UUID occupant = sectionOccupantTrain.get(trackSectionId);
            if (occupant == null || occupant.equals(trainOperationId)) {
                sectionStates.put(trackSectionId, TrackOccupancyState.FREE);
                sectionOccupantTrain.remove(trackSectionId);
            }
        }
    }

    public TrackOccupancyState getSectionState(UUID trackSectionId) {
        if (trackSectionId == null) return TrackOccupancyState.FREE;
        return sectionStates.getOrDefault(trackSectionId, TrackOccupancyState.FREE);
    }

    public void clear() {
        sectionStates.clear();
        sectionOccupantTrain.clear();
    }
}
