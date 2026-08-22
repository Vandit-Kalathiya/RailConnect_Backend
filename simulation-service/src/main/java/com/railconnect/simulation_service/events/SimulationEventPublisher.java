package com.railconnect.simulation_service.events;

public interface SimulationEventPublisher {
    void publishTrainState(TrainStateChangedEvent event);
    void publishDelayEvent(DelayInjectedEvent event);
    void publishDispatchDecision(DispatchDecisionEvent event);
    void publishClockTick(ClockTickEvent event);
}
