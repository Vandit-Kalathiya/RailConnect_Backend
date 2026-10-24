package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.CreateFullTrainRequest;
import com.railconnect.train_catalog_service.dto.FullTrainResponse;
import com.railconnect.train_catalog_service.dto.RakeTemplateDto;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Schedule;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.ScheduleRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrainServiceFullTrainTest {

    @Mock
    private TrainRepository trainRepository;

    @Mock
    private ScheduleRepository scheduleRepository;

    @Mock
    private CoachRepository coachRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private com.railconnect.train_catalog_service.repository.StationRepository stationRepository;

    private RakeTemplateRegistry rakeTemplateRegistry;
    private TrainServiceImpl trainService;

    @BeforeEach
    void setUp() {
        rakeTemplateRegistry = new RakeTemplateRegistry();
        trainService = new TrainServiceImpl(
                trainRepository,
                scheduleRepository,
                coachRepository,
                inventoryRepository,
                inventoryService,
                rakeTemplateRegistry,
                stationRepository
        );
    }

    @Test
    @DisplayName("getRakeTemplates returns standard realistic trainsets")
    void testGetRakeTemplates() {
        List<RakeTemplateDto> templates = trainService.getRakeTemplates();
        assertThat(templates).isNotEmpty();
        assertThat(templates).extracting(RakeTemplateDto::getCode)
                .contains("VANDE_BHARAT_16", "RAJDHANI_LHB_22", "SHATABDI_16", "SUPERFAST_22");

        RakeTemplateDto vb = trainService.getRakeTemplate("VANDE_BHARAT_16");
        assertThat(vb).isNotNull();
        assertThat(vb.getTotalCoaches()).isEqualTo(16);
        assertThat(vb.getTravelClasses()).contains("CC", "EC");
        assertThat(vb.getTotalCapacity()).isEqualTo(1196);
    }

    @Test
    @DisplayName("createFullTrain creates train, schedules, coaches and rolling inventory")
    void testCreateFullTrain() {
        Train mockTrain = new Train("train-uuid-1", "20901", "Vande Bharat Express", "VANDE_BHARAT", "MMCT", "GNC", "MON,TUE,WED");
        when(trainRepository.findByTrainNumber("20901")).thenReturn(Optional.empty());
        when(trainRepository.save(any())).thenReturn(mockTrain);
        when(trainRepository.findById("train-uuid-1")).thenReturn(Optional.of(mockTrain));

        List<Schedule> mockSchedules = List.of(
                new Schedule("s1", mockTrain, "MMCT", 1, null, "06:00", 0, 1),
                new Schedule("s2", mockTrain, "ADI", 2, "11:25", "11:30", 491, 1),
                new Schedule("s3", mockTrain, "GNC", 3, "12:25", null, 522, 1)
        );
        when(scheduleRepository.saveAll(any())).thenReturn(mockSchedules);

        List<Coach> mockCoaches = List.of(
                new Coach("c1", mockTrain, "C1", "CC", 78),
                new Coach("c2", mockTrain, "E1", "EC", 52)
        );
        when(coachRepository.saveAll(any())).thenReturn(mockCoaches);
        when(coachRepository.findByTrainId("train-uuid-1")).thenReturn(mockCoaches);

        CreateFullTrainRequest request = CreateFullTrainRequest.builder()
                .trainNumber("20901")
                .trainName("Vande Bharat Express")
                .trainType("VANDE_BHARAT")
                .sourceStationCode("MMCT")
                .destinationStationCode("GNC")
                .runsOnDays("MON,TUE,WED")
                .rakeTemplate("VANDE_BHARAT_16")
                .schedules(List.of(
                        new ScheduleDto(null, "MMCT", 1, null, "06:00", 0, 1),
                        new ScheduleDto(null, "ADI", 2, "11:25", "11:30", 491, 1),
                        new ScheduleDto(null, "GNC", 3, "12:25", null, 522, 1)
                ))
                .inventoryDays(15)
                .build();

        FullTrainResponse response = trainService.createFullTrain(request);

        assertThat(response).isNotNull();
        assertThat(response.getTrain().getTrainNumber()).isEqualTo("20901");
        assertThat(response.getTotalCoaches()).isEqualTo(2);
        assertThat(response.getTotalCapacity()).isEqualTo(130);
        assertThat(response.getCapacityByClass()).containsEntry("CC", 78).containsEntry("EC", 52);
        assertThat(response.getInventoriesGeneratedDays()).isEqualTo(15);

        verify(trainRepository).save(any());
        verify(scheduleRepository).saveAll(any());
        verify(coachRepository).saveAll(any());
    }
}
