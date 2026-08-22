package com.railconnect.simulation_service.scheduling.timetable;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.scheduling.generator.Leg;
import com.railconnect.simulation_service.scheduling.generator.Route;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimetableCalculatorTest {

    private TimetableCalculator timetableCalculator;

    @BeforeEach
    void setUp() {
        timetableCalculator = new TimetableCalculator();
    }

    @Test
    @DisplayName("Calculates realistic stops, halt durations, and arrival/departure timestamps")
    void calculateTimetableCorrectly() {
        UUID opId = UUID.randomUUID();
        String stationA = "ADI";
        String stationB = "BRC";
        String stationC = "ST";

        Leg leg1 = new Leg(stationA, stationB, "ADI-BRC", 100.0, 130.0, false);
        Leg leg2 = new Leg(stationB, stationC, "BRC-ST", 150.0, 130.0, true);

        Route route = new Route(stationA, stationC, LocalTime.of(6, 0), List.of(leg1, leg2));
        LocalDate journeyDate = LocalDate.of(2026, 9, 19);

        Timetable timetable = timetableCalculator.calculate(opId, route, journeyDate);

        List<ScheduleStop> stops = timetable.stops();
        assertEquals(3, stops.size());

        // Stop 1: Source
        ScheduleStop sourceStop = stops.get(0);
        assertEquals(stationA, sourceStop.getStationCode());
        assertTrue(sourceStop.isSource());
        assertFalse(sourceStop.isDestination());
        assertEquals(0, sourceStop.getDwellDurationSeconds());

        // Stop 2: Intermediate
        ScheduleStop intermediateStop = stops.get(1);
        assertEquals(stationB, intermediateStop.getStationCode());
        assertFalse(intermediateStop.isSource());
        assertFalse(intermediateStop.isDestination());
        assertEquals(180, intermediateStop.getDwellDurationSeconds());
        assertTrue(intermediateStop.getScheduledArrival().isBefore(intermediateStop.getScheduledDeparture()));

        // Stop 3: Destination
        ScheduleStop destStop = stops.get(2);
        assertEquals(stationC, destStop.getStationCode());
        assertFalse(destStop.isSource());
        assertTrue(destStop.isDestination());
        assertEquals(0, destStop.getDwellDurationSeconds());

        assertNotNull(timetable.totalTravelDuration());
        assertTrue(timetable.totalTravelDuration().toMinutes() > 100);
    }
}
