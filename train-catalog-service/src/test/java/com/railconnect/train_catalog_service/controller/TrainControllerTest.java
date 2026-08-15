package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.service.TrainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TrainControllerTest {

    private MockMvc mockMvc;

    @Mock
    private TrainService trainService;

    @InjectMocks
    private TrainController trainController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(trainController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void testSearchTrains() throws Exception {
        TrainSearchResponse response = new TrainSearchResponse(
                "train-1", "12951", "Rajdhani Express", "SUPERFAST",
                "NDLS", "MMCT", "16:55", "08:35", 940, LocalDate.now().plusDays(5), Collections.emptyList()
        );

        when(trainService.searchTrains(eq("NDLS"), eq("MMCT"), any(LocalDate.class)))
                .thenReturn(Collections.singletonList(response));

        mockMvc.perform(get("/api/v1/trains")
                        .param("origin", "NDLS")
                        .param("destination", "MMCT")
                        .param("travelDate", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].trainNumber").value("12951"))
                .andExpect(jsonPath("$.data[0].trainName").value("Rajdhani Express"));
    }

    @Test
    void testGetTrainById() throws Exception {
        TrainDto dto = new TrainDto("train-1", "12951", "Rajdhani Express", "SUPERFAST", "NDLS", "MMCT", "DAILY", true, Collections.emptyList());
        when(trainService.getTrainById("train-1")).thenReturn(dto);

        mockMvc.perform(get("/api/v1/trains/train-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.trainNumber").value("12951"));
    }
}
