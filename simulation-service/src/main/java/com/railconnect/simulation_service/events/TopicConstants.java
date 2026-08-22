package com.railconnect.simulation_service.events;

public final class TopicConstants {

    public static final String TRAIN_STATE_TOPIC = "simulation.train.state";
    public static final String DELAY_EVENT_TOPIC = "simulation.delay.event";
    public static final String DISPATCH_DECISION_TOPIC = "simulation.dispatch.decision";
    public static final String CLOCK_TICK_TOPIC = "simulation.clock.tick";

    private TopicConstants() {}
}
