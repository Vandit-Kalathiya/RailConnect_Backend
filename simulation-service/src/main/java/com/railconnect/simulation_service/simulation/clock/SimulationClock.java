package com.railconnect.simulation_service.simulation.clock;

import com.railconnect.simulation_service.domain.simulation.ClockMode;

import java.time.Duration;
import java.time.Instant;

public interface SimulationClock {
    Instant getSimulationTime();
    double getSpeed();
    ClockMode getMode();
    boolean isPaused();

    void initialize(Instant startSimulationTime, double speedFactor, ClockMode mode);
    void pause();
    void resume();
    void setSpeed(double factor);
    void advance(Duration duration);
    void reset(Instant toTime);
}
