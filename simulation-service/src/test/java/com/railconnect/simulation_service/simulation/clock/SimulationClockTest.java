package com.railconnect.simulation_service.simulation.clock;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationClockTest {

    private DefaultSimulationClock clock;

    @BeforeEach
    void setUp() {
        clock = new DefaultSimulationClock();
    }

    @Test
    @DisplayName("Clock initializes correctly and reports accurate virtual time")
    void initialization() {
        Instant startTime = Instant.parse("2026-09-19T06:00:00Z");
        clock.initialize(startTime, 1.0, ClockMode.REAL_TIME);

        assertEquals(1.0, clock.getSpeed());
        assertEquals(ClockMode.REAL_TIME, clock.getMode());
        assertFalse(clock.isPaused());

        Instant simTime = clock.getSimulationTime();
        assertTrue(simTime.isAfter(startTime.minusMillis(10)));
    }

    @Test
    @DisplayName("Pause freezes virtual simulation time until resumed")
    void pauseAndResume() throws InterruptedException {
        Instant startTime = Instant.parse("2026-09-19T06:00:00Z");
        clock.initialize(startTime, 1.0, ClockMode.REAL_TIME);

        clock.pause();
        assertTrue(clock.isPaused());
        assertEquals(ClockMode.PAUSED, clock.getMode());

        Instant pausedTime = clock.getSimulationTime();
        Thread.sleep(100);
        assertEquals(pausedTime, clock.getSimulationTime());

        clock.resume();
        assertFalse(clock.isPaused());
        assertEquals(ClockMode.REAL_TIME, clock.getMode());
    }

    @Test
    @DisplayName("Accelerated speed factor scales virtual time elapsed")
    void acceleratedClock() throws InterruptedException {
        Instant startTime = Instant.parse("2026-09-19T06:00:00Z");
        clock.initialize(startTime, 60.0, ClockMode.ACCELERATED);

        assertEquals(60.0, clock.getSpeed());
        assertEquals(ClockMode.ACCELERATED, clock.getMode());

        Thread.sleep(100); // 0.1s wall time * 60 = ~6s virtual time
        Instant simTime = clock.getSimulationTime();

        long secondsElapsed = Duration.between(startTime, simTime).toSeconds();
        assertTrue(secondsElapsed >= 5, "Virtual time should have advanced by ~6 seconds");
    }

    @Test
    @DisplayName("Manual clock advance shifts virtual time cleanly")
    void advanceClock() {
        Instant startTime = Instant.parse("2026-09-19T06:00:00Z");
        clock.initialize(startTime, 1.0, ClockMode.REAL_TIME);

        clock.advance(Duration.ofMinutes(15));
        Instant advanced = clock.getSimulationTime();

        long minutesDiff = Duration.between(startTime, advanced).toMinutes();
        assertEquals(15, minutesDiff);
    }
}
