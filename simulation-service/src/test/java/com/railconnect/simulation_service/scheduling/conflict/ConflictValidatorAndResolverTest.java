package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.generator.Leg;
import com.railconnect.simulation_service.scheduling.generator.Route;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class ConflictValidatorAndResolverTest {

    private ScheduleStopRepository scheduleStopRepository;
    private ConflictValidator conflictValidator;
    private ConflictResolver conflictResolver;

    @BeforeEach
    void setUp() {
        scheduleStopRepository = Mockito.mock(ScheduleStopRepository.class);
        conflictValidator = new ConflictValidator(scheduleStopRepository);

        List<ResolutionStrategy> strategies = List.of(
                new ShiftDepartureStrategy(),
                new ChangePlatformStrategy(),
                new ChangeHaltDurationStrategy()
        );
        conflictResolver = new ConflictResolver(strategies, conflictValidator);
    }

    @Test
    @DisplayName("Detects platform interval overlap and resolves via ShiftDeparture strategy")
    void detectAndResolvePlatformConflict() {
        String stationCode = "ADI";
        String platform = "1";
        UUID opId = UUID.randomUUID();

        Instant start = Instant.parse("2026-09-19T06:00:00Z");
        Instant end = Instant.parse("2026-09-19T06:15:00Z");

        ScheduleStop candidateStop1 = ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(opId)
                .stationCode(stationCode)
                .stationName("Ahmedabad")
                .platformNumber(platform)
                .stopSequence(1)
                .scheduledArrival(start)
                .scheduledDeparture(end)
                .isSource(true)
                .build();

        ScheduleStop candidateStop2 = ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(opId)
                .stationCode("BRC")
                .stationName("Vadodara")
                .platformNumber("2")
                .stopSequence(2)
                .scheduledArrival(start.plusSeconds(3600))
                .scheduledDeparture(start.plusSeconds(3600))
                .isDestination(true)
                .build();

        Timetable timetable = new Timetable(List.of(candidateStop1, candidateStop2));

        TrainCatalogDto train = TrainCatalogDto.builder()
                .id("train-12951")
                .trainNumber("12951")
                .trainType("RAJDHANI")
                .build();

        CandidateOperation candidate = new CandidateOperation(
                train,
                LocalDate.of(2026, 9, 19),
                UUID.randomUUID(),
                1,
                LocalTime.of(6, 0)
        );

        Leg leg = new Leg(stationCode, "BRC", "ADI-BRC", 100.0, 130.0, true);
        Route route = new Route(stationCode, "BRC", LocalTime.of(6, 0), List.of(leg));

        // Mock existing stop causing platform overlap
        ScheduleStop existingStop = ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(UUID.randomUUID())
                .stationCode(stationCode)
                .stationName("Ahmedabad")
                .platformNumber(platform)
                .stopSequence(1)
                .scheduledArrival(start.plusSeconds(300))
                .scheduledDeparture(end.plusSeconds(300))
                .build();

        when(scheduleStopRepository.findByStationCode(stationCode)).thenReturn(List.of(existingStop));

        List<Conflict> conflicts = conflictValidator.validate(candidate, timetable, route);
        assertEquals(1, conflicts.size());
        assertEquals(ConflictType.PLATFORM_OVERLAP, conflicts.get(0).type());

        // Resolve conflict
        ResolutionResult result = conflictResolver.resolve(candidate, timetable, route, conflicts);
        assertTrue(result.resolved());
        assertEquals("ShiftDeparture", result.strategyName());
        assertNotNull(result.timetable());
        assertTrue(result.timetable().departureTime().isAfter(start));
    }
}
