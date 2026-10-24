package com.railconnect.simulation_service.simulation.state;

import com.railconnect.simulation_service.domain.exception.IllegalStateTransitionException;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TrainRuntimeManager {

    private final Map<UUID, TrainRuntimeState> activeStates = new ConcurrentHashMap<>();

    public void register(TrainRuntimeState state) {
        if (state != null && state.getTrainOperationId() != null) {
            activeStates.put(state.getTrainOperationId(), state);
        }
    }

    public TrainRuntimeState get(UUID operationId) {
        if (operationId == null) return null;
        return activeStates.get(operationId);
    }

    public List<TrainRuntimeState> getActiveStates() {
        return Collections.unmodifiableList(new ArrayList<>(activeStates.values()));
    }

    public List<TrainRuntimeState> getRunningStates() {
        List<TrainRuntimeState> running = new ArrayList<>();
        for (TrainRuntimeState s : activeStates.values()) {
            if (s.getState() == TrainLifecycleState.RUNNING || s.getState() == TrainLifecycleState.APPROACHING_STATION || s.getState() == TrainLifecycleState.DELAYED) {
                running.add(s);
            }
        }
        return running;
    }

    public void transition(UUID operationId, TrainLifecycleState nextState) {
        TrainRuntimeState state = get(operationId);
        if (state == null) {
            return;
        }
        if (!state.getState().canTransitionTo(nextState)) {
            throw new IllegalStateTransitionException(state.getState(), nextState);
        }
        state.setState(nextState);
    }

    public void remove(UUID operationId) {
        if (operationId != null) {
            activeStates.remove(operationId);
        }
    }

    public void unregister(UUID operationId) {
        remove(operationId);
    }

    public void clear() {
        activeStates.clear();
    }

    public int count() {
        return activeStates.size();
    }
}
