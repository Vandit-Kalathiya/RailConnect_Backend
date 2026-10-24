package com.railconnect.booking_service.service;

import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.entity.Booking;
import com.railconnect.booking_service.event.BookingEventProducer;
import com.railconnect.booking_service.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class DepartureAlertService {

    private static final Logger log = LoggerFactory.getLogger(DepartureAlertService.class);

    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private final BookingEventProducer eventProducer;

    public DepartureAlertService(BookingRepository bookingRepository,
                                 BookingService bookingService,
                                 BookingEventProducer eventProducer) {
        this.bookingRepository = bookingRepository;
        this.bookingService = bookingService;
        this.eventProducer = eventProducer;
    }

    /**
     * Checks for confirmed bookings departing today or tomorrow where reminder has not been sent.
     * Scheduled every 5 minutes.
     */
    @Scheduled(fixedDelay = 300000)
    @Transactional
    public int sendDepartureReminders() {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(zone);
        LocalDate tomorrow = today.plusDays(1);

        List<Booking> upcoming = bookingRepository.findUpcomingConfirmedBookingsForAlert(today, tomorrow);
        if (upcoming.isEmpty()) {
            return 0;
        }

        log.info("Found {} confirmed upcoming bookings eligible for departure reminder alerts", upcoming.size());
        int count = 0;
        for (Booking booking : upcoming) {
            try {
                BookingDto dto = bookingService.getBookingById(booking.getId());
                eventProducer.publishDepartureReminder(booking.getPnr(), dto);
                booking.setDepartureAlertSent(true);
                bookingRepository.save(booking);
                count++;
                log.info("Dispatched departure reminder for PNR: {} (Train: {}, Date: {}, Departure: {})",
                        booking.getPnr(), booking.getTrainNumber(), booking.getTravelDate(), booking.getDepartureTime());
            } catch (Exception ex) {
                log.error("Failed to send departure reminder for PNR {}: {}", booking.getPnr(), ex.getMessage());
            }
        }
        return count;
    }
}
