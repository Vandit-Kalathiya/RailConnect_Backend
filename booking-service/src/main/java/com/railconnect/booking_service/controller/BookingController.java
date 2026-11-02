package com.railconnect.booking_service.controller;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.CancelBookingRequest;
import com.railconnect.booking_service.dto.CancellationDto;
import com.railconnect.booking_service.dto.ConfirmBookingRequest;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import com.railconnect.booking_service.service.BookingService;
import com.railconnect.booking_service.service.DepartureAlertService;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final DepartureAlertService departureAlertService;

    public BookingController(BookingService bookingService, DepartureAlertService departureAlertService) {
        this.bookingService = bookingService;
        this.departureAlertService = departureAlertService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BookingDto>> createBooking(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @Valid @RequestBody CreateBookingRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader, "usr_guest");
        BookingDto bookingDto = bookingService.createBooking(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(bookingDto, "Booking initiated successfully", correlationId));
    }

    @PostMapping("/{pnr}/confirm")
    public ResponseEntity<ApiResponse<BookingDto>> confirmBooking(
            @PathVariable String pnr,
            @RequestBody(required = false) ConfirmBookingRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String holdRef = request != null ? request.holdReference() : null;
        List<String> allocatedSeats = request != null ? request.allocatedSeats() : null;
        String status = (request != null && request.status() != null && !request.status().isBlank())
                ? request.status()
                : "CONFIRMED";
        BookingDto bookingDto = bookingService.confirmBooking(pnr, holdRef, allocatedSeats, status);
        return ResponseEntity.ok(ApiResponse.success(bookingDto, "Booking confirmed successfully", correlationId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BookingDto>> getBookingById(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        BookingDto bookingDto = bookingService.getBookingById(id);
        if (UserContext.isAuthenticated() 
                && !UserContext.isOwnerOrAdmin(bookingDto.getUserId())
                && !UserContext.isSupport()) {
            throw new com.railconnect.common.exception.ForbiddenException("Access denied: You do not have permission to view this booking");
        }
        return ResponseEntity.ok(ApiResponse.success(bookingDto, "Booking retrieved successfully", correlationId));
    }

    @GetMapping("/pnr/{pnr}")
    public ResponseEntity<ApiResponse<PnrStatusResponse>> getPnrStatus(
            @PathVariable String pnr,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        // No fallback identity: an anonymous request must not be attributed to a shared user,
        // otherwise the ownership check below could be satisfied by defaulting to it.
        String requesterUserId = resolveUserId(userIdHeader, null);
        PnrStatusResponse pnrStatus = bookingService.getPnrStatus(pnr, requesterUserId);
        return ResponseEntity.ok(ApiResponse.success(pnrStatus, "PNR status retrieved successfully", correlationId));
    }

    @GetMapping({"/user", "/my"})
    public ResponseEntity<ApiResponse<PageResponse<BookingDto>>> getUserBookings(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader, null);
        if (userId == null || userId.isBlank()) {
            PageResponse<BookingDto> emptyResponse = PageResponse.of(
                    Collections.emptyList(), page, size, 0, 0, true, true
            );
            return ResponseEntity.ok(ApiResponse.success(emptyResponse, "User bookings retrieved successfully", correlationId));
        }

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
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestBody(required = false) CancelBookingRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader, "usr_guest");
        CancellationDto cancellationDto = bookingService.cancelBooking(pnr, userId, request);
        return ResponseEntity.ok(ApiResponse.success(cancellationDto, "Booking cancelled successfully", correlationId));
    }

    @PostMapping("/alerts/departure-reminders")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triggerDepartureAlerts(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        int count = departureAlertService.sendDepartureReminders();
        return ResponseEntity.ok(ApiResponse.success(
                Map.of("dispatchedCount", count, "status", "SUCCESS"),
                "Dispatched " + count + " upcoming departure reminders",
                correlationId
        ));
    }

    private String resolveUserId(String userIdHeader, String fallback) {
        if (userIdHeader != null && !userIdHeader.isBlank()) {
            return userIdHeader.trim();
        }
        if (UserContext.isAuthenticated() && UserContext.getUserId() != null && !UserContext.getUserId().isBlank()) {
            return UserContext.getUserId().trim();
        }
        return fallback;
    }
}
