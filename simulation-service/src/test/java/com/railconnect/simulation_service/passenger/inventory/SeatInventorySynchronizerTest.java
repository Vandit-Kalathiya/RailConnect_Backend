package com.railconnect.simulation_service.passenger.inventory;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.domain.train.CoachType;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

class SeatInventorySynchronizerTest {

    private TrainOperationRepository trainOperationRepository;
    private MasterCatalogService masterCatalogService;
    private SeatInventorySynchronizer inventorySynchronizer;

    @BeforeEach
    void setUp() {
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        masterCatalogService = Mockito.mock(MasterCatalogService.class);
        inventorySynchronizer = new SeatInventorySynchronizer(trainOperationRepository, masterCatalogService);
    }

    @Test
    @DisplayName("Get coach inventory returns seat layout and availability counts")
    void getCoachInventory() {
        UUID coachId = UUID.randomUUID();
        CoachInventoryDto inv = inventorySynchronizer.getCoachInventory(coachId);
        assertNotNull(inv);
        assertEquals("B1", inv.coachNumber());
        assertEquals(72, inv.totalSeats());
        assertEquals(18, inv.availableSeats());
        assertEquals(54, inv.reservedSeats());
    }

    @Test
    @DisplayName("Get train occupancy summary aggregates total and class-wise capacity")
    void getTrainOccupancySummary() {
        UUID opId = UUID.randomUUID();
        TrainOperation op = TrainOperation.builder().id(opId).trainId("train-12951").trainNumber("12951").build();
        when(trainOperationRepository.findById(opId)).thenReturn(Optional.of(op));

        CoachCatalogDto c1 = CoachCatalogDto.builder().id(UUID.randomUUID().toString()).coachNumber("A1").travelClass("2A").totalSeats(54).build();
        CoachCatalogDto c2 = CoachCatalogDto.builder().id(UUID.randomUUID().toString()).coachNumber("B1").travelClass("3A").totalSeats(72).build();
        when(masterCatalogService.getTrainCoaches("train-12951")).thenReturn(List.of(c1, c2));

        TrainOccupancySummary summary = inventorySynchronizer.getTrainOccupancySummary(opId);
        assertNotNull(summary);
        assertEquals(126, summary.totalCapacity());
        assertEquals(100, summary.totalReserved());
        assertEquals(26, summary.totalAvailable());
    }
}
