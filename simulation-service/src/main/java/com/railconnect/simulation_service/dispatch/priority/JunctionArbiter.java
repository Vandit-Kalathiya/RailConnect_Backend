package com.railconnect.simulation_service.dispatch.priority;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JunctionArbiter {

    private final Map<UUID, UUID> junctionReservations = new ConcurrentHashMap<>();

    public synchronized boolean tryReserve(UUID junctionId, UUID trainOperationId) {
        if (junctionId == null || trainOperationId == null) {
            return false;
        }
        UUID current = junctionReservations.get(junctionId);
        if (current == null || current.equals(trainOperationId)) {
            junctionReservations.put(junctionId, trainOperationId);
            return true;
        }
        return false;
    }

    public synchronized void release(UUID junctionId, UUID trainOperationId) {
        if (junctionId != null) {
            UUID current = junctionReservations.get(junctionId);
            if (current != null && current.equals(trainOperationId)) {
                junctionReservations.remove(junctionId);
            }
        }
    }

    public boolean isReserved(UUID junctionId) {
        return junctionId != null && junctionReservations.containsKey(junctionId);
    }

    public void clear() {
        junctionReservations.clear();
    }
}
