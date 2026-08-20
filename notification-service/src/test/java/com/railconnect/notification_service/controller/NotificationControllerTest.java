package com.railconnect.notification_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    private MockMvc mockMvc;

    @Mock
    private NotificationService notificationService;

    @Mock
    private com.railconnect.notification_service.service.RealtimePushService realtimePushService;

    @InjectMocks
    private NotificationController notificationController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(notificationController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void testSendNotification() throws Exception {
        SendNotificationRequest request = new SendNotificationRequest(
                "user-1", "BOOKING_CONFIRMATION", "EMAIL", "user@railconnect.com",
                "Booking Confirmed", Collections.emptyMap()
        );
        NotificationDto response = new NotificationDto(
                "notif-1", "user-1", "BOOKING_CONFIRMATION", "EMAIL", "user@railconnect.com",
                "Booking Confirmed", "Your booking is confirmed.", "SENT", false, Instant.now()
        );

        when(notificationService.sendNotification(any(SendNotificationRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/notifications/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.channel").value("EMAIL"))
                .andExpect(jsonPath("$.data.status").value("SENT"));
    }
}
