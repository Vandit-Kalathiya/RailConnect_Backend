package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.HoldExpiredException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.common.exception.SeatUnavailableException;
import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.ConfirmSeatRequest;
import com.railconnect.train_catalog_service.dto.ConfirmSeatResponse;
import com.railconnect.train_catalog_service.dto.HoldSeatRequest;
import com.railconnect.train_catalog_service.dto.HoldSeatResponse;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.entity.SeatHold;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.entity.WaitlistEntry;
import com.railconnect.train_catalog_service.event.InventoryEventPublisher;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.SeatHoldRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import com.railconnect.train_catalog_service.repository.WaitlistEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InventoryServiceImpl implements InventoryService {

    private static final long HOLD_DURATION_SECONDS = 300; // 5 minutes TTL

    private final InventoryRepository inventoryRepository;
    private final SeatHoldRepository seatHoldRepository;
    private final WaitlistEntryRepository waitlistRepository;
    private final TrainRepository trainRepository;
    private final CoachRepository coachRepository;
    private final InventoryEventPublisher eventPublisher;

    public InventoryServiceImpl(InventoryRepository inventoryRepository,
                                SeatHoldRepository seatHoldRepository,
                                WaitlistEntryRepository waitlistRepository,
                                TrainRepository trainRepository,
                                CoachRepository coachRepository,
                                InventoryEventPublisher eventPublisher) {
        this.inventoryRepository = inventoryRepository;
        this.seatHoldRepository = seatHoldRepository;
        this.waitlistRepository = waitlistRepository;
        this.trainRepository = trainRepository;
        this.coachRepository = coachRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public AvailabilityResponse checkAvailability(String trainNumber, LocalDate travelDate, String travelClass) {
        Inventory inventory = getOrInitializeInventory(trainNumber, travelDate, travelClass);

        String status;
        if (inventory.getAvailableSeats() > 0) {
            status = "AVAILABLE";
        } else if (inventory.getRacAvailable() > 0) {
            status = "RAC";
        } else if (inventory.getWaitlistAvailable() > 0) {
            status = "WAITLIST";
        } else {
            status = "REGRET";
        }

        return new AvailabilityResponse(
                trainNumber,
                travelDate,
                travelClass,
                status,
                inventory.getAvailableSeats(),
                inventory.getRacAvailable(),
                inventory.getWaitlistAvailable()
        );
    }

    @Override
    @Transactional
    public HoldSeatResponse holdSeat(HoldSeatRequest request) {
        // Resolve train number -> UUID for all inventory/coach queries
        Train train = trainRepository.findByTrainNumber(request.getTrainId())
                .orElseThrow(() -> new ResourceNotFoundException("Train", "trainNumber", request.getTrainId()));
        String trainUuid = train.getId();

        Inventory inventory = inventoryRepository.findForUpdate(trainUuid, request.getTravelDate(), request.getTravelClass())
                .orElseGet(() -> getOrInitializeInventory(request.getTrainId(), request.getTravelDate(), request.getTravelClass()));

        int count = request.getPassengerCount();
        String allocationType;
        List<String> allocatedSeats = new ArrayList<>();
        int waitlistPosition = 0;

        if (inventory.getAvailableSeats() >= count) {
            allocationType = "CONFIRMED";
            inventory.setAvailableSeats(inventory.getAvailableSeats() - count);

            // Allocate sequential seat numbers
            int startSeat = inventory.getTotalSeats() - inventory.getAvailableSeats() - count + 1;
            List<Coach> coaches = coachRepository.findByTrainIdAndTravelClass(trainUuid, request.getTravelClass());
            String coachPrefix = !coaches.isEmpty() ? coaches.get(0).getCoachNumber() : "B1";
            for (int i = 0; i < count; i++) {
                allocatedSeats.add(coachPrefix + "-" + (startSeat + i));
            }
        } else if (inventory.getRacAvailable() >= count) {
            allocationType = "RAC";
            waitlistPosition = inventory.getRacSeats() - inventory.getRacAvailable() + 1;
            inventory.setRacAvailable(inventory.getRacAvailable() - count);
            for (int i = 0; i < count; i++) {
                allocatedSeats.add("RAC-" + (waitlistPosition + i));
            }
        } else if (inventory.getWaitlistAvailable() >= count) {
            allocationType = "WAITLIST";
            waitlistPosition = inventory.getWaitlistSeats() - inventory.getWaitlistAvailable() + 1;
            inventory.setWaitlistAvailable(inventory.getWaitlistAvailable() - count);
            for (int i = 0; i < count; i++) {
                allocatedSeats.add("WL-" + (waitlistPosition + i));
            }
        } else {
            throw new SeatUnavailableException("No seats available for the selected train, class, and date");
        }

        inventoryRepository.save(inventory);

        String holdRef = "HOLD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant expiresAt = Instant.now().plus(Duration.ofSeconds(HOLD_DURATION_SECONDS));

        SeatHold seatHold = new SeatHold(
                UUID.randomUUID().toString(),
                holdRef,
                request.getTrainId(),
                request.getTravelDate(),
                request.getTravelClass(),
                String.join(",", allocatedSeats),
                count,
                request.getUserId(),
                "HELD",
                expiresAt
        );
        seatHoldRepository.save(seatHold);

        HoldSeatResponse response = new HoldSeatResponse(
                holdRef,
                request.getTrainId(),
                request.getTravelDate(),
                request.getTravelClass(),
                allocationType,
                allocatedSeats,
                waitlistPosition,
                expiresAt,
                HOLD_DURATION_SECONDS
        );

        eventPublisher.publishSeatHeld(holdRef, response);
        return response;
    }

    @Override
    @Transactional
    public ConfirmSeatResponse confirmSeat(ConfirmSeatRequest request) {
        SeatHold seatHold = seatHoldRepository.findByHoldReference(request.getHoldReference())
                .orElseThrow(() -> new ResourceNotFoundException("SeatHold", "reference", request.getHoldReference()));

        if ("CONFIRMED".equalsIgnoreCase(seatHold.getStatus())) {
            return new ConfirmSeatResponse(
                    request.getPnr(),
                    seatHold.getTrainId(),
                    seatHold.getTravelClass(),
                    "CONFIRMED",
                    Arrays.asList(seatHold.getSeatNumbers().split(",")),
                    0
            );
        }

        if (seatHold.getExpiresAt().isBefore(Instant.now())) {
            seatHold.setStatus("EXPIRED");
            seatHoldRepository.save(seatHold);
            throw new HoldExpiredException("Seat hold has expired. Please re-initiate booking.");
        }

        seatHold.setStatus("CONFIRMED");
        seatHoldRepository.save(seatHold);

        List<String> seats = Arrays.asList(seatHold.getSeatNumbers().split(","));
        String status = seats.get(0).startsWith("WL-") ? "WAITLIST"
                : seats.get(0).startsWith("RAC-") ? "RAC" : "CONFIRMED";

        // Save waitlist / RAC entries if applicable
        if (request.getPassengers() != null) {
            for (int i = 0; i < request.getPassengers().size(); i++) {
                ConfirmSeatRequest.PassengerInfo p = request.getPassengers().get(i);
                if (!"CONFIRMED".equalsIgnoreCase(status)) {
                    WaitlistEntry entry = new WaitlistEntry(
                            UUID.randomUUID().toString(),
                            request.getPnr(),
                            seatHold.getTrainId(),
                            seatHold.getTravelDate(),
                            seatHold.getTravelClass(),
                            p.getPassengerId(),
                            p.getPassengerName(),
                            status,
                            i + 1,
                            "PENDING"
                    );
                    waitlistRepository.save(entry);
                }
            }
        }

        ConfirmSeatResponse response = new ConfirmSeatResponse(
                request.getPnr(),
                seatHold.getTrainId(),
                seatHold.getTravelClass(),
                status,
                seats,
                0
        );

        eventPublisher.publishSeatConfirmed(request.getPnr(), response);
        return response;
    }

    @Override
    @Transactional
    public void releaseSeatHold(String holdReference) {
        Optional<SeatHold> optionalHold = seatHoldRepository.findByHoldReference(holdReference);
        if (optionalHold.isEmpty()) {
            return;
        }

        SeatHold seatHold = optionalHold.get();
        if ("RELEASED".equalsIgnoreCase(seatHold.getStatus()) || "CANCELLED".equalsIgnoreCase(seatHold.getStatus())) {
            return;
        }

        seatHold.setStatus("RELEASED");
        seatHoldRepository.save(seatHold);

        inventoryRepository.findByTrainIdAndTravelDateAndTravelClass(
                seatHold.getTrainId(), seatHold.getTravelDate(), seatHold.getTravelClass()
        ).ifPresent(inv -> {
            inv.setAvailableSeats(Math.min(inv.getTotalSeats(), inv.getAvailableSeats() + seatHold.getHeldSeatsCount()));
            inventoryRepository.save(inv);
        });

        eventPublisher.publishSeatReleased(holdReference, seatHold);
    }

    @Override
    @Transactional
    public void processSeatCancellation(String trainId, LocalDate travelDate, String travelClass, int seatCount) {
        for (int i = 0; i < seatCount; i++) {
            Optional<WaitlistEntry> topRac = waitlistRepository.findTopByTrainIdAndTravelDateAndTravelClassAndEntryTypeAndStatusOrderByPositionAsc(
                    trainId, travelDate, travelClass, "RAC", "PENDING"
            );

            if (topRac.isPresent()) {
                WaitlistEntry racEntry = topRac.get();
                racEntry.setStatus("PROMOTED");
                racEntry.setUpdatedAt(Instant.now());
                waitlistRepository.save(racEntry);
                eventPublisher.publishRACPromoted(racEntry.getPnr(), racEntry);

                Optional<WaitlistEntry> topWl = waitlistRepository.findTopByTrainIdAndTravelDateAndTravelClassAndEntryTypeAndStatusOrderByPositionAsc(
                        trainId, travelDate, travelClass, "WAITLIST", "PENDING"
                );

                if (topWl.isPresent()) {
                    WaitlistEntry wlEntry = topWl.get();
                    wlEntry.setEntryType("RAC");
                    wlEntry.setUpdatedAt(Instant.now());
                    waitlistRepository.save(wlEntry);
                    eventPublisher.publishWaitlistPromoted(wlEntry.getPnr(), wlEntry);
                }
            } else {
                inventoryRepository.findByTrainIdAndTravelDateAndTravelClass(trainId, travelDate, travelClass)
                        .ifPresent(inv -> {
                            inv.setAvailableSeats(Math.min(inv.getTotalSeats(), inv.getAvailableSeats() + 1));
                            inventoryRepository.save(inv);
                        });
            }
        }
    }

    private Inventory getOrInitializeInventory(String trainNumber, LocalDate travelDate, String travelClass) {
        // trainNumber is the human-readable train number (e.g. "20902"), or fallback to UUID primary key.
        Train train = trainRepository.findByTrainNumber(trainNumber)
                .or(() -> trainRepository.findById(trainNumber))
                .orElseThrow(() -> new ResourceNotFoundException("Train", "trainNumber", trainNumber));
        String trainUuid = train.getId();

        return inventoryRepository.findByTrainIdAndTravelDateAndTravelClass(trainUuid, travelDate, travelClass)
                .orElseGet(() -> {
                    List<Coach> coaches = coachRepository.findByTrainIdAndTravelClass(trainUuid, travelClass);
                    int totalSeats = coaches.stream().mapToInt(Coach::getTotalSeats).sum();
                    if (totalSeats == 0) totalSeats = 72; // Default coach capacity

                    int racSeats = Math.max(10, totalSeats / 8);
                    int waitlistSeats = Math.max(20, totalSeats / 4);

                    Inventory newInv = new Inventory(
                            UUID.randomUUID().toString(),
                            train,
                            travelDate,
                            travelClass,
                            totalSeats,
                            racSeats,
                            waitlistSeats
                    );
                    return inventoryRepository.save(newInv);
                });
    }
}
