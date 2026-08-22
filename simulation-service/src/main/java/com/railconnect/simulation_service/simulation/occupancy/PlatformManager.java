package com.railconnect.simulation_service.simulation.occupancy;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PlatformManager {

    private final Map<String, UUID> platformOccupants = new ConcurrentHashMap<>();

    public boolean isPlatformFree(String stationCode, String platformNumber) {
        String key = stationCode + ":" + platformNumber;
        return !platformOccupants.containsKey(key);
    }

    public String assignPlatform(String stationCode, UUID trainOperationId) {
        if (stationCode == null || trainOperationId == null) {
            return "1";
        }

        // Standard platform selection: Try platforms 1 to 4
        for (int p = 1; p <= 4; p++) {
            String pNum = String.valueOf(p);
            String key = stationCode + ":" + pNum;
            if (!platformOccupants.containsKey(key)) {
                platformOccupants.put(key, trainOperationId);
                return pNum;
            }
        }

        // Fallback to platform 1
        platformOccupants.put(stationCode + ":1", trainOperationId);
        return "1";
    }

    public void releasePlatform(String stationCode, String platformNumber, UUID trainOperationId) {
        if (stationCode != null && platformNumber != null) {
            String key = stationCode + ":" + platformNumber;
            UUID occupant = platformOccupants.get(key);
            if (occupant == null || occupant.equals(trainOperationId)) {
                platformOccupants.remove(key);
            }
        }
    }

    public void clear() {
        platformOccupants.clear();
    }
}
