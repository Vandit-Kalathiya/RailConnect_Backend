package com.railconnect.booking_service.service;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.CancelBookingRequest;
import com.railconnect.booking_service.dto.CancellationDto;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import com.railconnect.booking_service.entity.Booking;
import com.railconnect.booking_service.entity.BookingPassenger;
import com.railconnect.booking_service.entity.Cancellation;
import com.railconnect.booking_service.event.BookingEventPublisher;
import com.railconnect.booking_service.repository.BookingAuditLogRepository;
import com.railconnect.booking_service.repository.BookingPassengerRepository;
import com.railconnect.booking_service.repository.BookingRepository;
import com.railconnect.booking_service.repository.CancellationRepository;
import com.railconnect.common.exception.BusinessRuleException;
import com.railconnect.common.exception.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingPassengerRepository passengerRepository;

    @Mock
    private CancellationRepository cancellationRepository;

    @Mock
    private BookingAuditLogRepository auditLogRepository;

    @Mock
    private BookingEventPublisher eventPublisher;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private Booking sampleBooking;

    @BeforeEach
    void setUp() {
        sampleBooking = new Booking(
                "booking-1", "2849102847", "user-1", "train-1", "12951", "Rajdhani Express",
                "NDLS", "MMCT", LocalDate.now().plusDays(5), "3A", "GENERAL",
                BigDecimal.valueOf(1850.00), "INITIATED"
        );
    }

    @Test
    void testCreateBookingSuccess() {
        CreateBookingRequest.CreateBookingPassengerRequest pReq =
                new CreateBookingRequest.CreateBookingPassengerRequest("John Doe", 30, "MALE", "LOWER");
        CreateBookingRequest request = new CreateBookingRequest(
                "train-1", "12951", "Rajdhani Express", "NDLS", "MMCT",
                LocalDate.now().plusDays(5), "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                Collections.singletonList(pReq)
        );

        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);
        when(passengerRepository.save(any(BookingPassenger.class))).thenReturn(
                new BookingPassenger("p-1", sampleBooking, "John Doe", 30, "MALE", "LOWER", null, "PENDING")
        );

        BookingDto created = bookingService.createBooking("user-1", request);

        assertNotNull(created);
        assertEquals("2849102847", created.getPnr());
        assertEquals("INITIATED", created.getStatus());
        verify(eventPublisher, times(1)).publishBookingCreated(anyString(), any());
    }

    @Test
    void testCreateBookingRejectsHistoricTravelDate() {
        CreateBookingRequest.CreateBookingPassengerRequest pReq =
                new CreateBookingRequest.CreateBookingPassengerRequest("Jane Doe", 25, "FEMALE", "UPPER");
        // yesterday
        CreateBookingRequest request = new CreateBookingRequest(
                "train-1", "12951", "Rajdhani Express", "NDLS", "MMCT",
                LocalDate.now().minusDays(1), "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                Collections.singletonList(pReq)
        );

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> bookingService.createBooking("user-1", request));
        assertTrue(ex.getMessage().toLowerCase().contains("past"),
                "Error message should mention 'past' but was: " + ex.getMessage());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void testCreateBookingRejectsDepartedTrainToday() {
        ZoneId istZone = ZoneId.of("Asia/Kolkata");
        LocalTime nowIst = LocalTime.now(istZone);

        // We use 00:01 as the fixed "already departed" time.
        // This is guaranteed to be before 'now' for 23h 59m of every day.
        // Skip only in the 1-minute window right at midnight (00:00–00:01) to avoid flakiness.
        if (nowIst.isBefore(LocalTime.of(0, 2))) {
            // Too close to midnight — "00:01" is effectively "now", skip.
            return;
        }

        // "00:01" is always in the past relative to any IST time after 00:02.
        String pastDepTime = "00:01";

        CreateBookingRequest.CreateBookingPassengerRequest pReq =
                new CreateBookingRequest.CreateBookingPassengerRequest("Raj Kumar", 40, "MALE", "LOWER");
        CreateBookingRequest request = new CreateBookingRequest(
                "train-1", "12951", "Rajdhani Express", "NDLS", "MMCT",
                LocalDate.now(istZone), pastDepTime, "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                Collections.singletonList(pReq)
        );

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> bookingService.createBooking("user-1", request));
        assertTrue(ex.getMessage().toLowerCase().contains("depart"),
                "Error message should mention departure but was: " + ex.getMessage());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void testCreateBookingAllowsFutureSameDayDeparture() {
        ZoneId istZone = ZoneId.of("Asia/Kolkata");
        LocalTime nowIst = LocalTime.now(istZone);

        // We use 23:59 as the fixed "future" departure time.
        // This is guaranteed to be after 'now' for 23h 54m of every day.
        // Skip only in the last 5-minute window before midnight to avoid flakiness.
        if (!nowIst.isBefore(LocalTime.of(23, 54))) {
            // Too close to midnight — "23:59" is effectively "now" or already past, skip.
            return;
        }

        // "23:59" is always in the future relative to any IST time before 23:54.
        String futureDepTime = "23:59";

        Booking todayBooking = new Booking(
                "booking-2", "1234567890", "user-1", "train-1", "12951", "Rajdhani Express",
                "NDLS", "MMCT", LocalDate.now(istZone), "3A", "GENERAL",
                BigDecimal.valueOf(1850.00), "INITIATED"
        );

        CreateBookingRequest.CreateBookingPassengerRequest pReq =
                new CreateBookingRequest.CreateBookingPassengerRequest("Priya Sharma", 32, "FEMALE", "LOWER");
        CreateBookingRequest request = new CreateBookingRequest(
                "train-1", "12951", "Rajdhani Express", "NDLS", "MMCT",
                LocalDate.now(istZone), futureDepTime, "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                Collections.singletonList(pReq)
        );

        when(bookingRepository.save(any(Booking.class))).thenReturn(todayBooking);
        when(passengerRepository.save(any(BookingPassenger.class))).thenReturn(
                new BookingPassenger("p-2", todayBooking, "Priya Sharma", 32, "FEMALE", "LOWER", null, "PENDING")
        );

        assertDoesNotThrow(() -> bookingService.createBooking("user-1", request),
                "Should not throw for a future same-day departure at 23:59");
    }

    @Test
    void testGetPnrStatusSuccess() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.emptyList());

        PnrStatusResponse status = bookingService.getPnrStatus("2849102847", "user-1");

        assertNotNull(status);
        assertEquals("2849102847", status.getPnr());
        assertEquals("12951", status.getTrainNumber());
    }

    @Test
    void testGetPnrStatusIsDeniedForAnotherUser() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));

        // Knowing the PNR must not be enough to read someone else's booking.
        assertThrows(ForbiddenException.class,
                () -> bookingService.getPnrStatus("2849102847", "different-user"));
    }

    @Test
    void testGetPnrStatusIsDeniedForAnonymousCaller() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));

        assertThrows(ForbiddenException.class,
                () -> bookingService.getPnrStatus("2849102847", null));
    }

    @Test
    void testCancelBookingSuccess() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.emptyList());
        when(cancellationRepository.save(any(Cancellation.class))).thenReturn(
                new Cancellation("c-1", "booking-1", "2849102847", "Change of plans",
                        BigDecimal.valueOf(1665.00), BigDecimal.valueOf(185.00))
        );

        CancellationDto cancellation = bookingService.cancelBooking("2849102847", "user-1",
                new CancelBookingRequest("Change of plans"));

        assertNotNull(cancellation);
        assertEquals("2849102847", cancellation.getPnr());
        assertEquals("CANCELLED", sampleBooking.getStatus());
        verify(eventPublisher, times(1)).publishBookingCancelled(eq("2849102847"), any());
    }

    @Test
    void testConfirmBookingAllocatesSeatsWhenNotProvided() {
        BookingPassenger p1 = new BookingPassenger("p-1", sampleBooking, "John Doe", 30, "MALE", "LOWER", null, "PENDING");
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.singletonList(p1));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        BookingDto confirmed = bookingService.confirmBooking("2849102847", "HOLD-XYZ", null, "CONFIRMED");

        assertNotNull(confirmed);
        assertEquals("CONFIRMED", confirmed.getStatus());
        assertNotNull(p1.getAllocatedSeat());
        assertTrue(p1.getAllocatedSeat().contains("B2-21"));
        assertEquals("CONFIRMED", p1.getStatus());
        verify(eventPublisher, times(1)).publishBookingConfirmed(eq("2849102847"), any());
    }

    @Test
    void testConfirmBookingStillSuppressesEventForAnAlreadyConfirmedBooking() {
        // The duplicate-suppression guard must still work: on a genuine repeat confirmation the
        // event must NOT be published twice. This is the counterpart to
        // testConfirmBookingAllocatesSeatsWhenNotProvided, so that neither "always publish" nor
        // "never publish" can pass the suite.
        sampleBooking.setStatus("CONFIRMED");
        BookingPassenger p1 = new BookingPassenger("p-1", sampleBooking, "John Doe", 30, "MALE", "LOWER", null, "CONFIRMED");
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.singletonList(p1));
        when(bookingRepository.save(any(Booking.class))).thenReturn(sampleBooking);

        bookingService.confirmBooking("2849102847", "HOLD-XYZ", null, "CONFIRMED");

        verify(eventPublisher, never()).publishBookingConfirmed(any(), any());
    }
}
