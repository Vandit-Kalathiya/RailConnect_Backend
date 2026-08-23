package com.railconnect.booking_service.controller;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.CancelBookingRequest;
import com.railconnect.booking_service.dto.CancellationDto;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import com.railconnect.booking_service.service.BookingService;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BookingDto>> createBooking(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @Valid @RequestBody CreateBookingRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        BookingDto bookingDto = bookingService.createBooking(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(bookingDto, "Booking initiated successfully", correlationId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BookingDto>> getBookingById(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        BookingDto bookingDto = bookingService.getBookingById(id);
        if (com.railconnect.common.context.UserContext.isAuthenticated() 
                && !com.railconnect.common.context.UserContext.isOwnerOrAdmin(bookingDto.getUserId())
                && !com.railconnect.common.context.UserContext.isSupport()) {
            throw new com.railconnect.common.exception.ForbiddenException("Access denied: You do not have permission to view this booking");
        }
        return ResponseEntity.ok(ApiResponse.success(bookingDto, "Booking retrieved successfully", correlationId));
    }

    @GetMapping("/pnr/{pnr}")
    public ResponseEntity<ApiResponse<PnrStatusResponse>> getPnrStatus(
            @PathVariable String pnr,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        PnrStatusResponse pnrStatus = bookingService.getPnrStatus(pnr);
        return ResponseEntity.ok(ApiResponse.success(pnrStatus, "PNR status retrieved successfully", correlationId));
    }

    @GetMapping("/user")
    public ResponseEntity<ApiResponse<PageResponse<BookingDto>>> getUserBookings(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        Page<BookingDto> resultPage = bookingService.getUserBookings(
                userId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        PageResponse<BookingDto> pageResponse = PageResponse.of(
                resultPage.getContent(),
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                resultPage.isFirst(),
                resultPage.isLast()
        );
        return ResponseEntity.ok(ApiResponse.success(pageResponse, "User bookings retrieved successfully", correlationId));
    }

    @PostMapping("/{pnr}/cancel")
    public ResponseEntity<ApiResponse<CancellationDto>> cancelBooking(
            @PathVariable String pnr,
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @RequestBody(required = false) CancelBookingRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        CancellationDto cancellationDto = bookingService.cancelBooking(pnr, userId, request);
        return ResponseEntity.ok(ApiResponse.success(cancellationDto, "Booking cancelled successfully", correlationId));
    }
}
