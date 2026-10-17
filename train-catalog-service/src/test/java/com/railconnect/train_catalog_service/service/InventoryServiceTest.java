package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.HoldSeatRequest;
import com.railconnect.train_catalog_service.dto.HoldSeatResponse;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.event.InventoryEventPublisher;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.SeatHoldRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import com.railconnect.train_catalog_service.repository.WaitlistEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private SeatHoldRepository seatHoldRepository;

    @Mock
    private WaitlistEntryRepository waitlistRepository;

    @Mock
    private TrainRepository trainRepository;

    @Mock
    private CoachRepository coachRepository;

    @Mock
    private InventoryEventPublisher eventPublisher;

    @InjectMocks
    private InventoryServiceImpl inventoryService;

    private Train sampleTrain;
    private Inventory sampleInventory;
    private LocalDate travelDate;

    @BeforeEach
    void setUp() {
        sampleTrain = new Train("train-1", "12951", "Rajdhani Express", "SUPERFAST", "NDLS", "MMCT", "DAILY");
        travelDate = LocalDate.now().plusDays(5);
        sampleInventory = new Inventory("inv-1", sampleTrain, travelDate, "3A", 72, 10, 20);

        lenient().when(trainRepository.findByTrainNumber(any())).thenReturn(Optional.of(sampleTrain));
        lenient().when(trainRepository.findById(any())).thenReturn(Optional.of(sampleTrain));
    }

    @Test
    void testCheckAvailabilityAvailable() {
        when(inventoryRepository.findByTrainIdAndTravelDateAndTravelClass("train-1", travelDate, "3A"))
                .thenReturn(Optional.of(sampleInventory));

        AvailabilityResponse response = inventoryService.checkAvailability("train-1", travelDate, "3A");

        assertNotNull(response);
        assertEquals("AVAILABLE", response.getStatus());
        assertEquals(72, response.getAvailableCount());
    }

    @Test
    void testHoldSeatSuccess() {
        when(inventoryRepository.findForUpdate("train-1", travelDate, "3A"))
                .thenReturn(Optional.of(sampleInventory));
        when(coachRepository.findByTrainIdAndTravelClass("train-1", "3A"))
                .thenReturn(Collections.emptyList());

        HoldSeatRequest request = new HoldSeatRequest("train-1", travelDate, "3A", 2, "user-1", null);
        HoldSeatResponse response = inventoryService.holdSeat(request);

        assertNotNull(response);
        assertEquals("CONFIRMED", response.getAllocationType());
        assertEquals(2, response.getAllocatedSeats().size());
        assertEquals(70, sampleInventory.getAvailableSeats());
        verify(eventPublisher, times(1)).publishSeatHeld(any(), any());
    }

    @Test
    void testReleaseSeatHold() {
        inventoryService.releaseSeatHold("HOLD-TEST123");
        // Should execute smoothly without throwing exceptions
        verify(eventPublisher, never()).publishSeatReleased(any(), any());
    }
}
