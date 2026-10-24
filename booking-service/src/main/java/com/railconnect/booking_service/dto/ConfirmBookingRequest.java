package com.railconnect.booking_service.dto;

import java.util.List;

public record ConfirmBookingRequest(
    String holdReference,
    List<String> allocatedSeats,
    String status
) {}
