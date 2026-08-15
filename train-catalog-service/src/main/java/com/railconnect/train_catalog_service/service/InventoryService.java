package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.ConfirmSeatRequest;
import com.railconnect.train_catalog_service.dto.ConfirmSeatResponse;
import com.railconnect.train_catalog_service.dto.HoldSeatRequest;
import com.railconnect.train_catalog_service.dto.HoldSeatResponse;

import java.time.LocalDate;

public interface InventoryService {
    AvailabilityResponse checkAvailability(String trainId, LocalDate travelDate, String travelClass);
    HoldSeatResponse holdSeat(HoldSeatRequest request);
    ConfirmSeatResponse confirmSeat(ConfirmSeatRequest request);
    void releaseSeatHold(String holdReference);
    void processSeatCancellation(String trainId, LocalDate travelDate, String travelClass, int seatCount);
}
