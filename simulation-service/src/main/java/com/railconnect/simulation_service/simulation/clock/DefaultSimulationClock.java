package com.railconnect.simulation_service.simulation.clock;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class DefaultSimulationClock implements SimulationClock {

    private volatile Instant simulationAnchor;
    private volatile Instant wallClockAnchor;
    private volatile Instant pausedSimulationTime;
    private volatile double speed = 1.0;
    private volatile ClockMode mode = ClockMode.REAL_TIME;
    private volatile boolean paused = false;

    public DefaultSimulationClock() {
        Instant now = Instant.now();
        this.simulationAnchor = now;
        this.wallClockAnchor = now;
        this.pausedSimulationTime = now;
    }

    @Override
    public synchronized void initialize(Instant startSimulationTime, double speedFactor, ClockMode mode) {
        if (startSimulationTime == null) {
            startSimulationTime = Instant.now();
        }
        if (speedFactor <= 0) {
            speedFactor = 1.0;
        }
        Instant wallNow = Instant.now();
        this.simulationAnchor = startSimulationTime;
        this.wallClockAnchor = wallNow;
        this.pausedSimulationTime = startSimulationTime;
        this.speed = speedFactor;
        this.mode = mode != null ? mode : (speedFactor == 1.0 ? ClockMode.REAL_TIME : ClockMode.ACCELERATED);
        this.paused = false;
    }

    @Override
    public Instant getSimulationTime() {
        if (paused) {
            return pausedSimulationTime;
        }
        Duration elapsedWall = Duration.between(wallClockAnchor, Instant.now());
        long nanosElapsed = (long) (elapsedWall.toNanos() * speed);
        return simulationAnchor.plusNanos(nanosElapsed);
    }

    @Override
    public double getSpeed() {
        return speed;
    }

    @Override
    public ClockMode getMode() {
        return mode;
    }

    @Override
    public boolean isPaused() {
        return paused;
    }

    @Override
    public synchronized void pause() {
        if (!paused) {
            this.pausedSimulationTime = getSimulationTime();
            this.paused = true;
            this.mode = ClockMode.PAUSED;
        }
    }

    @Override
    public synchronized void resume() {
        if (paused) {
            Instant wallNow = Instant.now();
            this.simulationAnchor = pausedSimulationTime;
            this.wallClockAnchor = wallNow;
            this.paused = false;
            this.mode = (speed == 1.0) ? ClockMode.REAL_TIME : ClockMode.ACCELERATED;
        }
    }

    @Override
    public synchronized void setSpeed(double factor) {
        if (factor <= 0) {
            throw new IllegalArgumentException("Speed factor must be positive");
        }
        Instant currentSimTime = getSimulationTime();
        Instant wallNow = Instant.now();
        this.simulationAnchor = currentSimTime;
        this.wallClockAnchor = wallNow;
        this.speed = factor;
        if (!paused) {
            this.mode = (factor == 1.0) ? ClockMode.REAL_TIME : ClockMode.ACCELERATED;
        }
    }

    @Override
    public synchronized void advance(Duration duration) {
        if (duration == null || duration.isNegative()) {
            throw new IllegalArgumentException("Advance duration must not be null or negative");
        }
        if (paused) {
            this.pausedSimulationTime = this.pausedSimulationTime.plus(duration);
        } else {
            this.simulationAnchor = this.simulationAnchor.plus(duration);
        }
    }

    @Override
    public synchronized void reset(Instant toTime) {
        if (toTime == null) {
            toTime = Instant.now();
        }
        Instant wallNow = Instant.now();
        this.simulationAnchor = toTime;
        this.wallClockAnchor = wallNow;
        this.pausedSimulationTime = toTime;
    }
}
