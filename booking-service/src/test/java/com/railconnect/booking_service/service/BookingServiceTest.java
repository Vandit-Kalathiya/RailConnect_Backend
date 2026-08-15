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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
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
        verify(eventPublisher, times(1)).publishBookingCreated(eq("2849102847"), any());
    }

    @Test
    void testGetPnrStatusSuccess() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.emptyList());

        PnrStatusResponse status = bookingService.getPnrStatus("2849102847");

        assertNotNull(status);
        assertEquals("2849102847", status.getPnr());
        assertEquals("12951", status.getTrainNumber());
    }

    @Test
    void testCancelBookingSuccess() {
        when(bookingRepository.findByPnr("2849102847")).thenReturn(Optional.of(sampleBooking));
        when(passengerRepository.findByBookingId("booking-1")).thenReturn(Collections.emptyList());
        when(cancellationRepository.save(any(Cancellation.class))).thenReturn(
                new Cancellation("c-1", "booking-1", "2849102847", "Change of plans", BigDecimal.valueOf(1665.00), BigDecimal.valueOf(185.00))
        );

        CancellationDto cancellation = bookingService.cancelBooking("2849102847", "user-1", new CancelBookingRequest("Change of plans"));

        assertNotNull(cancellation);
        assertEquals("2849102847", cancellation.getPnr());
        assertEquals("CANCELLED", sampleBooking.getStatus());
        verify(eventPublisher, times(1)).publishBookingCancelled(eq("2849102847"), any());
    }
}
