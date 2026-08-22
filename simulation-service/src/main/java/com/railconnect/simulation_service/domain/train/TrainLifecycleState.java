package com.railconnect.simulation_service.domain.train;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum TrainLifecycleState {
    SCHEDULED,
    READY,
    BOARDING,
    DEPARTED,
    RUNNING,
    APPROACHING_STATION,
    ARRIVED,
    DWELLING,
    ARRIVED_DESTINATION,
    COMPLETED,
    DELAYED,
    HELD,
    SIDELINED,
    DIVERTED,
    CANCELLED,
    TERMINATED,
    EMERGENCY;

    private static final Map<TrainLifecycleState, Set<TrainLifecycleState>> TRANSITION_TABLE;

    static {
        Map<TrainLifecycleState, Set<TrainLifecycleState>> table = new EnumMap<>(TrainLifecycleState.class);

        table.put(SCHEDULED, EnumSet.of(READY, CANCELLED));
        table.put(READY, EnumSet.of(BOARDING, CANCELLED, EMERGENCY));
        table.put(BOARDING, EnumSet.of(DEPARTED, CANCELLED, EMERGENCY, DELAYED));
        table.put(DEPARTED, EnumSet.of(RUNNING, DELAYED, HELD, EMERGENCY));
        table.put(RUNNING, EnumSet.of(APPROACHING_STATION, ARRIVED_DESTINATION, DELAYED, HELD, SIDELINED, DIVERTED, TERMINATED, EMERGENCY));
        table.put(APPROACHING_STATION, EnumSet.of(ARRIVED, DELAYED, HELD, SIDELINED, EMERGENCY));
        table.put(ARRIVED, EnumSet.of(DWELLING, DELAYED, HELD, TERMINATED, EMERGENCY));
        table.put(DWELLING, EnumSet.of(DEPARTED, DELAYED, HELD, SIDELINED, TERMINATED, EMERGENCY));
        table.put(ARRIVED_DESTINATION, EnumSet.of(COMPLETED, TERMINATED));
        table.put(COMPLETED, Collections.emptySet());
        table.put(DELAYED, EnumSet.of(RUNNING, DEPARTED, APPROACHING_STATION, ARRIVED, DWELLING, HELD, SIDELINED, DIVERTED, TERMINATED, EMERGENCY));
        table.put(HELD, EnumSet.of(RUNNING, DEPARTED, DWELLING, SIDELINED, DIVERTED, DELAYED, TERMINATED, EMERGENCY));
        table.put(SIDELINED, EnumSet.of(RUNNING, DEPARTED, HELD, DELAYED, TERMINATED, EMERGENCY));
        table.put(DIVERTED, EnumSet.of(RUNNING, APPROACHING_STATION, DELAYED, HELD, TERMINATED, EMERGENCY));
        table.put(CANCELLED, Collections.emptySet());
        table.put(TERMINATED, Collections.emptySet());
        table.put(EMERGENCY, EnumSet.of(HELD, TERMINATED, CANCELLED, RUNNING));

        TRANSITION_TABLE = Collections.unmodifiableMap(table);
    }

    public boolean canTransitionTo(TrainLifecycleState next) {
        if (next == null) {
            return false;
        }
        Set<TrainLifecycleState> allowed = TRANSITION_TABLE.get(this);
        return allowed != null && allowed.contains(next);
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == TERMINATED;
    }

    public boolean isActive() {
        return !isTerminal() && this != SCHEDULED;
    }
}
