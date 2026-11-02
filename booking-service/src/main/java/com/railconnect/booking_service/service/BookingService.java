package com.railconnect.booking_service.service;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.CancelBookingRequest;
import com.railconnect.booking_service.dto.CancellationDto;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface BookingService {
    BookingDto createBooking(String userId, CreateBookingRequest request);
    BookingDto confirmBooking(String pnr, String holdReference, List<String> allocatedSeats, String status);
    CancellationDto cancelBooking(String pnr, String userId, CancelBookingRequest request);
    /**
     * Returns PNR details attributed to {@code requesterUserId}.
     * <p>
     * The PNR alone must never authorize access to private booking data, so the booking owner is
     * verified against the requester. A {@link com.railconnect.common.exception.ForbiddenException}
     * is thrown when they differ.
     */
    PnrStatusResponse getPnrStatus(String pnr, String requesterUserId);
    Page<BookingDto> getUserBookings(String userId, Pageable pageable);
    BookingDto getBookingById(String id);
}
