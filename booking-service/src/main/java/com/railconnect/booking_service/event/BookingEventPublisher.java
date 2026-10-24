package com.railconnect.booking_service.event;

public interface BookingEventPublisher {
    void publishBookingCreated(String pnr, Object payload);
    void publishBookingConfirmed(String pnr, Object payload);
    void publishBookingCancelled(String pnr, Object payload);
    void publishBookingExpired(String pnr, Object payload);
    void publishTatkalBookingOpened(String trainId, Object payload);
    void publishDepartureReminder(String pnr, Object payload);
}
