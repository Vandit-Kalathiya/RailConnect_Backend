package com.railconnect.booking_service.service;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.BookingPassengerDto;
import com.railconnect.booking_service.dto.CancelBookingRequest;
import com.railconnect.booking_service.dto.CancellationDto;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import com.railconnect.booking_service.entity.Booking;
import com.railconnect.booking_service.entity.BookingAuditLog;
import com.railconnect.booking_service.entity.BookingPassenger;
import com.railconnect.booking_service.entity.Cancellation;
import com.railconnect.booking_service.event.BookingEventPublisher;
import com.railconnect.booking_service.repository.BookingAuditLogRepository;
import com.railconnect.booking_service.repository.BookingPassengerRepository;
import com.railconnect.booking_service.repository.BookingRepository;
import com.railconnect.booking_service.repository.CancellationRepository;
import com.railconnect.common.exception.BusinessRuleException;
import com.railconnect.common.exception.ForbiddenException;
import com.railconnect.common.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class BookingServiceImpl implements BookingService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookingRepository;
    private final BookingPassengerRepository passengerRepository;
    private final CancellationRepository cancellationRepository;
    private final BookingAuditLogRepository auditLogRepository;
    private final BookingEventPublisher eventPublisher;

    public BookingServiceImpl(BookingRepository bookingRepository,
                              BookingPassengerRepository passengerRepository,
                              CancellationRepository cancellationRepository,
                              BookingAuditLogRepository auditLogRepository,
                              BookingEventPublisher eventPublisher) {
        this.bookingRepository = bookingRepository;
        this.passengerRepository = passengerRepository;
        this.cancellationRepository = cancellationRepository;
        this.auditLogRepository = auditLogRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public BookingDto createBooking(String userId, CreateBookingRequest request) {
        ZoneId istZone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(istZone);

        // Date and Time Validations
        if (request.getTravelDate().isBefore(today)) {
            throw new BusinessRuleException("Cannot book ticket for a past travel date: " + request.getTravelDate());
        }

        if (request.getTravelDate().isEqual(today) && request.getDepartureTime() != null && !request.getDepartureTime().isBlank()) {
            try {
                String depTimeStr = request.getDepartureTime().trim();
                LocalTime depTime;
                if (depTimeStr.length() == 5) {
                    depTime = LocalTime.parse(depTimeStr);
                } else if (depTimeStr.length() >= 8) {
                    depTime = LocalTime.parse(depTimeStr.substring(0, 8));
                } else {
                    depTime = LocalTime.parse(depTimeStr);
                }
                LocalTime nowTime = LocalTime.now(istZone);
                if (depTime.isBefore(nowTime)) {
                    throw new BusinessRuleException("Train " + request.getTrainNumber() + " has already departed at " + depTime + ". Ticket booking is closed.");
                }
            } catch (DateTimeParseException ignored) {
            }
        }

        // Tatkal Validation Rules
        if ("TATKAL".equalsIgnoreCase(request.getQuota()) || "PREMIUM_TATKAL".equalsIgnoreCase(request.getQuota())) {
            if (request.getPassengers().size() > 4) {
                throw new BusinessRuleException("Tatkal quota permits maximum 4 passengers per booking");
            }
            validateTatkalBookingWindow(request.getTravelDate(), request.getTravelClass());
        }

        String pnr = generatePnr();

        String initialStatus = (request.getStatus() != null && !request.getStatus().isBlank())
                ? request.getStatus()
                : "INITIATED";

        Booking booking = new Booking(
                UUID.randomUUID().toString(),
                pnr,
                userId,
                request.getTrainId(),
                request.getTrainNumber(),
                request.getTrainName(),
                request.getOriginStationCode(),
                request.getDestinationStationCode(),
                request.getTravelDate(),
                request.getTravelClass(),
                request.getQuota(),
                request.getTotalFare(),
                initialStatus
        );
        booking.setDepartureTime(request.getDepartureTime());
        if (request.getHoldReference() != null && !request.getHoldReference().isBlank()) {
            booking.setHoldReference(request.getHoldReference());
        }

        Booking savedBooking = bookingRepository.save(booking);

        List<BookingPassenger> passengers = new ArrayList<>();
        int pIndex = 1;
        for (CreateBookingRequest.CreateBookingPassengerRequest pReq : request.getPassengers()) {
            String seat = pReq.getAllocatedSeat();
            if (seat == null || seat.isBlank()) {
                seat = generateSeatAllocation(request.getTravelClass(), pIndex, pReq.getBerthPreference());
            }
            String pStatus = "CONFIRMED".equalsIgnoreCase(initialStatus) ? "CONFIRMED" : "PENDING";
            BookingPassenger bp = new BookingPassenger(
                    UUID.randomUUID().toString(),
                    savedBooking,
                    pReq.getFullName(),
                    pReq.getAge(),
                    pReq.getGender(),
                    pReq.getBerthPreference(),
                    seat,
                    pStatus
            );
            passengers.add(passengerRepository.save(bp));
            pIndex++;
        }

        savedBooking.setPassengers(passengers);

        auditLogRepository.save(new BookingAuditLog(
                UUID.randomUUID().toString(),
                savedBooking.getId(),
                "BOOKING_INITIATED",
                "Booking created with PNR: " + pnr
        ));

        BookingDto dto = mapToDto(savedBooking);
        eventPublisher.publishBookingCreated(pnr, dto);
        return dto;
    }

    @Override
    @Transactional
    public BookingDto confirmBooking(String pnr, String holdReference, List<String> allocatedSeats, String status) {
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", "pnr", pnr));

        // Capture the prior status BEFORE mutating it. Reading it back after setStatus() would
        // always yield the new value and make the duplicate-suppression check below always true,
        // which would swallow the first, legitimate BookingConfirmed event.
        boolean alreadyConfirmed = "CONFIRMED".equalsIgnoreCase(booking.getStatus());

        String targetStatus = status != null ? status : "CONFIRMED";
        booking.setStatus(targetStatus);
        if (holdReference != null && !holdReference.isBlank()) {
            booking.setHoldReference(holdReference);
        }
        booking.setUpdatedAt(Instant.now());

        List<BookingPassenger> passengers = passengerRepository.findByBookingId(booking.getId());
        for (int i = 0; i < passengers.size(); i++) {
            BookingPassenger p = passengers.get(i);
            if (allocatedSeats != null && i < allocatedSeats.size() && allocatedSeats.get(i) != null && !allocatedSeats.get(i).isBlank()) {
                p.setAllocatedSeat(allocatedSeats.get(i));
            } else if (p.getAllocatedSeat() == null || p.getAllocatedSeat().isBlank()) {
                p.setAllocatedSeat(generateSeatAllocation(booking.getTravelClass(), i + 1, p.getBerthPreference()));
            }
            p.setStatus(targetStatus);
            passengerRepository.save(p);
        }

        boolean duplicateConfirmation = alreadyConfirmed;
        Booking saved = bookingRepository.save(booking);

        auditLogRepository.save(new BookingAuditLog(
                UUID.randomUUID().toString(),
                saved.getId(),
                "BOOKING_CONFIRMED",
                "Booking confirmed with status: " + booking.getStatus()
        ));

        BookingDto dto = mapToDto(saved);
        if (!duplicateConfirmation) {
            eventPublisher.publishBookingConfirmed(pnr, dto);
        } else {
            log.info(">> [BOOKING] Booking PNR '{}' was already CONFIRMED. Suppressing duplicate BookingConfirmed event.", pnr);
        }
        return dto;
    }

    @Override
    @Transactional
    public CancellationDto cancelBooking(String pnr, String userId, CancelBookingRequest request) {
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", "pnr", pnr));

        if ("CANCELLED".equalsIgnoreCase(booking.getStatus())) {
            throw new BusinessRuleException("Booking is already cancelled");
        }

        BigDecimal cancellationFee;
        BigDecimal refundAmount;

        // Cancellation charges rule (Flat 10% fee if more than 48h, 25% if 12-48h, 50% if <12h)
        LocalDate today = LocalDate.now();
        if (booking.getTravelDate().isAfter(today.plusDays(2))) {
            cancellationFee = booking.getTotalFare().multiply(BigDecimal.valueOf(0.10)).setScale(2, RoundingMode.HALF_UP);
        } else if (booking.getTravelDate().isAfter(today)) {
            cancellationFee = booking.getTotalFare().multiply(BigDecimal.valueOf(0.25)).setScale(2, RoundingMode.HALF_UP);
        } else {
            cancellationFee = booking.getTotalFare().multiply(BigDecimal.valueOf(0.50)).setScale(2, RoundingMode.HALF_UP);
        }
        refundAmount = booking.getTotalFare().subtract(cancellationFee);

        booking.setStatus("CANCELLED");
        booking.setUpdatedAt(Instant.now());
        bookingRepository.save(booking);

        List<BookingPassenger> passengers = passengerRepository.findByBookingId(booking.getId());
        for (BookingPassenger p : passengers) {
            p.setStatus("CANCELLED");
            passengerRepository.save(p);
        }

        Cancellation cancellation = new Cancellation(
                UUID.randomUUID().toString(),
                booking.getId(),
                pnr,
                request != null ? request.getReason() : "User requested cancellation",
                refundAmount,
                cancellationFee
        );
        Cancellation savedCancellation = cancellationRepository.save(cancellation);

        auditLogRepository.save(new BookingAuditLog(
                UUID.randomUUID().toString(),
                booking.getId(),
                "BOOKING_CANCELLED",
                "Booking cancelled. Refund: " + refundAmount + ", Fee: " + cancellationFee
        ));

        CancellationDto dto = new CancellationDto(
                savedCancellation.getId(),
                savedCancellation.getBookingId(),
                savedCancellation.getPnr(),
                savedCancellation.getReason(),
                savedCancellation.getRefundAmount(),
                savedCancellation.getCancellationFee(),
                savedCancellation.getCreatedAt()
        );

        eventPublisher.publishBookingCancelled(pnr, dto);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PnrStatusResponse getPnrStatus(String pnr, String requesterUserId) {
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", "pnr", pnr));

        // A PNR is not authorization. Without this check any caller could read any passenger's
        // booking details by guessing a 10-digit number.
        if (requesterUserId == null || requesterUserId.isBlank()
                || !requesterUserId.equals(booking.getUserId())) {
            throw new ForbiddenException("This booking does not belong to the requesting user");
        }

        List<BookingPassenger> passengers = passengerRepository.findByBookingId(booking.getId());
        List<BookingPassengerDto> passengerDtos = passengers.stream()
                .map(this::mapPassengerToDto)
                .collect(Collectors.toList());

        return new PnrStatusResponse(
                booking.getPnr(),
                booking.getTrainNumber(),
                booking.getTrainName(),
                booking.getOriginStationCode(),
                booking.getDestinationStationCode(),
                booking.getTravelDate(),
                booking.getTravelClass(),
                booking.getQuota(),
                booking.getTotalFare(),
                booking.getStatus(),
                passengerDtos,
                booking.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BookingDto> getUserBookings(String userId, Pageable pageable) {
        return bookingRepository.findByUserId(userId, pageable)
                .map(this::mapToDto);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDto getBookingById(String id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", "id", id));
        return mapToDto(booking);
    }

    private String generatePnr() {
        // Generates standard 10-digit PNR
        long num = 1000000000L + (long)(RANDOM.nextDouble() * 9000000000L);
        return String.valueOf(num);
    }

    private void validateTatkalBookingWindow(LocalDate travelDate, String travelClass) {
        ZoneId istZone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(istZone);
        LocalTime now = LocalTime.now(istZone);

        // Tatkal opens 1 day prior to journey date
        if (travelDate.isAfter(today.plusDays(1))) {
            throw new BusinessRuleException("Tatkal booking only opens 1 day prior to departure");
        }

        boolean isAc = "1A".equalsIgnoreCase(travelClass) || "2A".equalsIgnoreCase(travelClass)
                || "3A".equalsIgnoreCase(travelClass) || "CC".equalsIgnoreCase(travelClass) || "EC".equalsIgnoreCase(travelClass);

        if (travelDate.equals(today.plusDays(1))) {
            if (isAc && now.isBefore(LocalTime.of(10, 0))) {
                throw new BusinessRuleException("Tatkal booking for AC classes opens at 10:00 AM IST");
            }
            if (!isAc && now.isBefore(LocalTime.of(11, 0))) {
                throw new BusinessRuleException("Tatkal booking for Non-AC classes opens at 11:00 AM IST");
            }
        }
    }

    private BookingDto mapToDto(Booking booking) {
        List<BookingPassengerDto> passengerDtos = passengerRepository.findByBookingId(booking.getId()).stream()
                .map(this::mapPassengerToDto)
                .collect(Collectors.toList());

        return new BookingDto(
                booking.getId(),
                booking.getPnr(),
                booking.getUserId(),
                booking.getTrainId(),
                booking.getTrainNumber(),
                booking.getTrainName(),
                booking.getOriginStationCode(),
                booking.getDestinationStationCode(),
                booking.getTravelDate(),
                booking.getDepartureTime(),
                booking.getTravelClass(),
                booking.getQuota(),
                booking.getTotalFare(),
                booking.getStatus(),
                booking.getHoldReference(),
                passengerDtos,
                booking.getCreatedAt(),
                booking.getUpdatedAt()
        );
    }

    private String generateSeatAllocation(String travelClass, int passengerIndex, String berthPreference) {
        String cls = (travelClass != null) ? travelClass.trim().toUpperCase() : "3A";
        String pref = (berthPreference != null && !berthPreference.isBlank()) ? berthPreference.toUpperCase() : null;

        return switch (cls) {
            case "1A", "FIRST_AC" -> {
                String bType = pref != null ? pref : "LOWER";
                yield "H1-Cabin " + (char) ('A' + ((passengerIndex - 1) / 2)) + " (" + bType + ")";
            }
            case "2A", "SECOND_AC" -> {
                int seatNum = 20 + passengerIndex;
                String bType = pref != null ? pref : (passengerIndex % 2 == 1 ? "LOWER" : "UPPER");
                yield "A1-" + seatNum + " (" + bType + ")";
            }
            case "CC", "AC_CHAIR_CAR" -> {
                int seatNum = 12 + passengerIndex;
                String pos = pref != null ? pref : (passengerIndex % 2 == 1 ? "WINDOW" : "AISLE");
                yield "C1-" + seatNum + " (" + pos + ")";
            }
            case "EC", "EXECUTIVE_CHAIR_CAR", "EXEC_CHAIR_CAR" -> {
                int seatNum = 8 + passengerIndex;
                yield "E1-" + seatNum + " (WINDOW)";
            }
            case "SL", "SLEEPER" -> {
                int seatNum = 30 + passengerIndex;
                String bType = pref != null ? pref : (passengerIndex % 3 == 1 ? "LOWER" : passengerIndex % 3 == 2 ? "MIDDLE" : "UPPER");
                yield "S2-" + seatNum + " (" + bType + ")";
            }
            case "2S", "SECOND_SEATING" -> {
                int seatNum = 40 + passengerIndex;
                yield "D1-" + seatNum + " (WINDOW)";
            }
            default -> { // 3A, 3E, THIRD_AC
                int seatNum = 20 + passengerIndex;
                String bType = pref != null ? pref : (passengerIndex % 3 == 1 ? "LOWER" : passengerIndex % 3 == 2 ? "MIDDLE" : "UPPER");
                yield "B2-" + seatNum + " (" + bType + ")";
            }
        };
    }

    private BookingPassengerDto mapPassengerToDto(BookingPassenger passenger) {
        return new BookingPassengerDto(
                passenger.getId(),
                passenger.getFullName(),
                passenger.getAge(),
                passenger.getGender(),
                passenger.getBerthPreference(),
                passenger.getAllocatedSeat(),
                passenger.getStatus()
        );
    }
}
