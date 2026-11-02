package com.railconnect.booking_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railconnect.booking_service.dto.BookingDto;
import com.railconnect.booking_service.dto.CreateBookingRequest;
import com.railconnect.booking_service.dto.PnrStatusResponse;
import com.railconnect.booking_service.service.BookingService;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

        private MockMvc mockMvc;

        @Mock
        private BookingService bookingService;

        @Mock
        private com.railconnect.booking_service.service.DepartureAlertService departureAlertService;

        @InjectMocks
        private BookingController bookingController;

        private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

        @BeforeEach
        void setUp() {
                mockMvc = MockMvcBuilders.standaloneSetup(bookingController)
                                .setControllerAdvice(new GlobalExceptionHandler())
                                .build();
        }

        @Test
        void testCreateBookingSuccess() throws Exception {
                CreateBookingRequest.CreateBookingPassengerRequest pReq = new CreateBookingRequest.CreateBookingPassengerRequest(
                                "John Doe", 30, "MALE", "LOWER");
                CreateBookingRequest request = new CreateBookingRequest(
                                "train-1", "12951", "Rajdhani Express", "NDLS", "MMCT",
                                LocalDate.now().plusDays(5), "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                                Collections.singletonList(pReq));

                BookingDto responseDto = new BookingDto(
                                "booking-1", "2849102847", "user-1", "train-1", "12951", "Rajdhani Express",
                                "NDLS", "MMCT", LocalDate.now().plusDays(5), "3A", "GENERAL",
                                BigDecimal.valueOf(1850.00), "INITIATED", null, Collections.emptyList(),
                                Instant.now(), Instant.now());

                when(bookingService.createBooking(eq("user-1"), any(CreateBookingRequest.class)))
                                .thenReturn(responseDto);

                mockMvc.perform(post("/api/v1/bookings")
                                .header(SecurityConstants.USER_ID_HEADER, "user-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.pnr").value("2849102847"))
                                .andExpect(jsonPath("$.data.trainNumber").value("12951"));
        }

        @Test
        void testGetPnrStatusSuccess() throws Exception {
                PnrStatusResponse response = new PnrStatusResponse(
                                "2849102847", "12951", "Rajdhani Express", "NDLS", "MMCT",
                                LocalDate.now().plusDays(5), "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                                "CONFIRMED", Collections.emptyList(), Instant.now());

                when(bookingService.getPnrStatus("2849102847", "user-1")).thenReturn(response);

                mockMvc.perform(get("/api/v1/bookings/pnr/2849102847")
                                .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.pnr").value("2849102847"))
                                .andExpect(jsonPath("$.data.bookingStatus").value("CONFIRMED"));
        }

        @Test
        void testGetPnrStatusForwardsCallerIdentityToService() throws Exception {
                PnrStatusResponse response = new PnrStatusResponse(
                                "2849102847", "12951", "Rajdhani Express", "NDLS", "MMCT",
                                LocalDate.now().plusDays(5), "3A", "GENERAL", BigDecimal.valueOf(1850.00),
                                "CONFIRMED", Collections.emptyList(), Instant.now());

                when(bookingService.getPnrStatus("2849102847", "user-1")).thenReturn(response);

                mockMvc.perform(get("/api/v1/bookings/pnr/2849102847")
                                .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                                .andExpect(status().isOk());

                // The controller must attribute the read to the caller, never to a shared default.
                verify(bookingService).getPnrStatus("2849102847", "user-1");
        }

        @Test
        void testConfirmBookingSuccess() throws Exception {
                BookingDto responseDto = new BookingDto(
                                "booking-1", "2849102847", "user-1", "train-1", "12951", "Rajdhani Express",
                                "NDLS", "MMCT", LocalDate.now().plusDays(5), "3A", "GENERAL",
                                BigDecimal.valueOf(1850.00), "CONFIRMED", "HOLD-123", Collections.emptyList(),
                                Instant.now(), Instant.now());

                when(bookingService.confirmBooking(eq("2849102847"), any(), any(), eq("CONFIRMED")))
                                .thenReturn(responseDto);

                mockMvc.perform(post("/api/v1/bookings/2849102847/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"holdReference\":\"HOLD-123\",\"status\":\"CONFIRMED\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.pnr").value("2849102847"))
                                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        }
}