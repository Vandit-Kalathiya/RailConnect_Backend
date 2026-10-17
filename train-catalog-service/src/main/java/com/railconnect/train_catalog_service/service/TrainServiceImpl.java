package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.CoachDto;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.entity.Schedule;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.ScheduleRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TrainServiceImpl implements TrainService {

    private final TrainRepository trainRepository;
    private final ScheduleRepository scheduleRepository;
    private final CoachRepository coachRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryService inventoryService;

    public TrainServiceImpl(TrainRepository trainRepository,
                            ScheduleRepository scheduleRepository,
                            CoachRepository coachRepository,
                            InventoryRepository inventoryRepository,
                            InventoryService inventoryService) {
        this.trainRepository = trainRepository;
        this.scheduleRepository = scheduleRepository;
        this.coachRepository = coachRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryService = inventoryService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrainSearchResponse> searchTrains(String origin, String destination, LocalDate travelDate) {
        ZoneId istZone = ZoneId.of("Asia/Kolkata");
        LocalDate today = LocalDate.now(istZone);
        if (travelDate == null) {
            travelDate = today;
        }

        LocalTime nowTime = LocalTime.now(istZone);
        boolean isToday = travelDate.isEqual(today);
        boolean isPast = travelDate.isBefore(today);

        List<Train> trains = trainRepository.findTrainsBetweenStations(origin, destination);
        List<TrainSearchResponse> results = new ArrayList<>();

        for (Train train : trains) {
            List<Schedule> schedules = scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId());
            Schedule originSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(origin))
                    .findFirst().orElse(null);
            Schedule destSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(destination))
                    .findFirst().orElse(null);

            if (originSchedule != null && destSchedule != null && originSchedule.getStopNumber() < destSchedule.getStopNumber()) {
                int distanceKm = Math.max(0, (destSchedule.getDistanceKm() - originSchedule.getDistanceKm()));
                int durationMinutes = calculateDurationMinutes(originSchedule, destSchedule);

                List<Coach> coaches = coachRepository.findByTrainId(train.getId());
                Set<String> travelClasses = coaches.stream()
                        .map(Coach::getTravelClass)
                        .collect(Collectors.toSet());

                List<AvailabilityResponse> classAvailabilities = new ArrayList<>();
                for (String travelClass : travelClasses) {
                    AvailabilityResponse availability = inventoryService.checkAvailability(train.getTrainNumber(), travelDate, travelClass);
                    int classFare = calculateClassFare(travelClass, distanceKm, train.getTrainType());
                    availability.setFare(classFare);
                    classAvailabilities.add(availability);
                }

                // Check departure timing
                boolean departed = false;
                boolean bookable = true;
                String departureStatus = "ON_TIME";
                Long minutesUntilDeparture = null;

                LocalTime depTime = parseTimeSafe(originSchedule.getDepartureTime());
                if (isPast) {
                    departed = true;
                    bookable = false;
                    departureStatus = "DEPARTED";
                    minutesUntilDeparture = 0L;
                } else if (depTime != null) {
                    if (isToday) {
                        if (depTime.isBefore(nowTime)) {
                            departed = true;
                            bookable = false;
                            departureStatus = "DEPARTED";
                            minutesUntilDeparture = 0L;
                        } else {
                            minutesUntilDeparture = Duration.between(nowTime, depTime).toMinutes();
                            departureStatus = "ON_TIME";
                        }
                    } else {
                        departureStatus = "SCHEDULED";
                    }
                }

                TrainSearchResponse searchResponse = new TrainSearchResponse(
                        train.getId(),
                        train.getTrainNumber(),
                        train.getTrainName(),
                        train.getTrainType(),
                        origin,
                        destination,
                        originSchedule.getDepartureTime(),
                        destSchedule.getArrivalTime(),
                        durationMinutes,
                        travelDate,
                        classAvailabilities,
                        departed,
                        bookable,
                        departureStatus,
                        minutesUntilDeparture
                );
                results.add(searchResponse);
            }
        }
        return results;
    }

    private LocalTime parseTimeSafe(String timeStr) {
        if (timeStr == null || timeStr.isBlank()) {
            return null;
        }
        try {
            String clean = timeStr.trim();
            if (clean.length() == 5) {
                return LocalTime.parse(clean);
            } else if (clean.length() >= 8) {
                return LocalTime.parse(clean.substring(0, 8));
            }
            return LocalTime.parse(clean);
        } catch (Exception e) {
            return null;
        }
    }

    private int calculateDurationMinutes(Schedule origin, Schedule dest) {
        LocalTime dep = parseTimeSafe(origin.getDepartureTime());
        LocalTime arr = parseTimeSafe(dest.getArrivalTime());
        if (dep == null || arr == null) {
            return 360;
        }
        int daysDiff = Math.max(0, dest.getDayNumber() - origin.getDayNumber());
        int minutes = (int) Duration.between(dep, arr).toMinutes();
        if (daysDiff > 0) {
            minutes += daysDiff * 24 * 60;
        } else if (minutes < 0) {
            minutes += 24 * 60;
        }
        return Math.max(15, minutes);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "trains_all")
    public List<TrainDto> getAllTrains() {
        return trainRepository.findAll().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "trains", key = "#id")
    public TrainDto getTrainById(String id) {
        Train train = trainRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "id", id));
        return mapToDto(train);
    }

    @Override
    @Transactional(readOnly = true)
    public TrainDto getTrainByNumber(String trainNumber) {
        Train train = trainRepository.findByTrainNumber(trainNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "trainNumber", trainNumber));
        return mapToDto(train);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "train_schedules", key = "#trainId")
    public List<ScheduleDto> getTrainSchedule(String trainId) {
        if (!trainRepository.existsById(trainId)) {
            throw new ResourceNotFoundException("Train", "id", trainId);
        }
        return scheduleRepository.findByTrainIdOrderByStopNumberAsc(trainId).stream()
                .map(this::mapScheduleToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    @CacheEvict(value = {"trains", "train_schedules"}, allEntries = true)
    public TrainDto createOrUpdateTrain(TrainDto dto) {
        if (dto == null || dto.getTrainNumber() == null) {
            throw new IllegalArgumentException("Train number is required");
        }

        Optional<Train> existing = trainRepository.findByTrainNumber(dto.getTrainNumber());
        Train train;
        if (existing.isPresent()) {
            train = existing.get();
            train.setTrainName(dto.getTrainName() != null ? dto.getTrainName() : train.getTrainName());
            train.setTrainType(dto.getTrainType() != null ? dto.getTrainType() : train.getTrainType());
            train.setSourceStationCode(dto.getSourceStationCode() != null ? dto.getSourceStationCode() : train.getSourceStationCode());
            train.setDestinationStationCode(dto.getDestinationStationCode() != null ? dto.getDestinationStationCode() : train.getDestinationStationCode());
            train.setRunsOnDays(dto.getRunsOnDays() != null ? dto.getRunsOnDays() : train.getRunsOnDays());
            train.setActive(dto.isActive());
        } else {
            train = new Train(
                    dto.getId() != null ? dto.getId() : UUID.randomUUID().toString(),
                    dto.getTrainNumber(),
                    dto.getTrainName(),
                    dto.getTrainType(),
                    dto.getSourceStationCode(),
                    dto.getDestinationStationCode(),
                    dto.getRunsOnDays() != null ? dto.getRunsOnDays() : "MON,TUE,WED,THU,FRI,SAT,SUN"
            );
            train.setActive(dto.isActive());
        }

        Train saved = trainRepository.save(train);

        if (dto.getSchedules() != null && !dto.getSchedules().isEmpty()) {
            saveTrainSchedules(saved.getId(), dto.getSchedules());
        }

        return mapToDto(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = {"trains", "train_schedules"}, allEntries = true)
    public List<TrainDto> saveTrainsBatch(List<TrainDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }

        List<TrainDto> results = new ArrayList<>(dtos.size());
        for (TrainDto dto : dtos) {
            results.add(createOrUpdateTrain(dto));
        }
        return results;
    }

    @Override
    @Transactional
    @CacheEvict(value = "train_schedules", key = "#trainId")
    public List<ScheduleDto> saveTrainSchedules(String trainId, List<ScheduleDto> schedules) {
        Train train = trainRepository.findById(trainId)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "id", trainId));

        // Remove old schedules for clean idempotency
        List<Schedule> existing = scheduleRepository.findByTrainIdOrderByStopNumberAsc(trainId);
        scheduleRepository.deleteAll(existing);

        List<Schedule> toSave = new ArrayList<>();
        int stopNum = 1;
        for (ScheduleDto dto : schedules) {
            Schedule schedule = new Schedule(
                    dto.getId() != null ? dto.getId() : UUID.randomUUID().toString(),
                    train,
                    dto.getStationCode(),
                    dto.getStopNumber() > 0 ? dto.getStopNumber() : stopNum++,
                    dto.getArrivalTime(),
                    dto.getDepartureTime(),
                    dto.getDistanceKm(),
                    dto.getDayNumber() > 0 ? dto.getDayNumber() : 1
            );
            toSave.add(schedule);
        }

        List<Schedule> saved = scheduleRepository.saveAll(toSave);
        return saved.stream().map(this::mapScheduleToDto).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public List<CoachDto> saveTrainCoaches(String trainId, List<CoachDto> coaches) {
        Train train = trainRepository.findById(trainId)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "id", trainId));

        // Delete existing coaches
        List<Coach> existing = coachRepository.findByTrainId(trainId);
        coachRepository.deleteAll(existing);

        List<Coach> toSave = new ArrayList<>();
        for (CoachDto dto : coaches) {
            Coach coach = new Coach(
                    dto.getId() != null ? dto.getId() : UUID.randomUUID().toString(),
                    train,
                    dto.getCoachNumber(),
                    dto.getTravelClass(),
                    dto.getTotalSeats() > 0 ? dto.getTotalSeats() : 72
            );
            toSave.add(coach);
        }

        List<Coach> saved = coachRepository.saveAll(toSave);
        return saved.stream()
                .map(c -> new CoachDto(c.getId(), trainId, c.getCoachNumber(), c.getTravelClass(), c.getTotalSeats()))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void generateRollingInventory(String trainId, int days) {
        Train train = trainRepository.findById(trainId)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "id", trainId));

        List<Coach> coaches = coachRepository.findByTrainId(trainId);
        if (coaches.isEmpty()) {
            return;
        }

        // Group total seats by travel class
        java.util.Map<String, Integer> seatsByClass = coaches.stream()
                .collect(Collectors.groupingBy(Coach::getTravelClass, Collectors.summingInt(Coach::getTotalSeats)));

        LocalDate startDate = LocalDate.now();
        for (int i = 0; i < days; i++) {
            LocalDate travelDate = startDate.plusDays(i);
            for (var entry : seatsByClass.entrySet()) {
                String travelClass = entry.getKey();
                int totalSeats = entry.getValue();
                int racSeats = Math.max(4, (int) (totalSeats * 0.15));
                int waitlistSeats = Math.max(10, (int) (totalSeats * 0.30));

                Optional<Inventory> existingInv = inventoryRepository.findByTrainIdAndTravelDateAndTravelClass(trainId, travelDate, travelClass);
                if (existingInv.isEmpty()) {
                    Inventory inv = new Inventory(
                            UUID.randomUUID().toString(),
                            train,
                            travelDate,
                            travelClass,
                            totalSeats,
                            racSeats,
                            waitlistSeats
                    );
                    inventoryRepository.save(inv);
                }
            }
        }
    }

    private TrainDto mapToDto(Train train) {
        List<ScheduleDto> schedules = scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId()).stream()
                .map(this::mapScheduleToDto)
                .collect(Collectors.toList());

        return new TrainDto(
                train.getId(),
                train.getTrainNumber(),
                train.getTrainName(),
                train.getTrainType(),
                train.getSourceStationCode(),
                train.getDestinationStationCode(),
                train.getRunsOnDays(),
                train.isActive(),
                schedules
        );
    }

    private ScheduleDto mapScheduleToDto(Schedule schedule) {
        return new ScheduleDto(
                schedule.getId(),
                schedule.getStationCode(),
                schedule.getStopNumber(),
                schedule.getArrivalTime(),
                schedule.getDepartureTime(),
                schedule.getDistanceKm(),
                schedule.getDayNumber()
        );
    }

    public static int calculateClassFare(String travelClass, int distanceKm, String trainType) {
        int dist = distanceKm > 0 ? distanceKm : 493;
        int base;
        double ratePerKm;
        String cls = travelClass != null ? travelClass.toUpperCase() : "3A";

        switch (cls) {
            case "1A":
            case "FIRST_AC":
                base = 1400;
                ratePerKm = 2.1;
                break;
            case "2A":
            case "SECOND_AC":
                base = 950;
                ratePerKm = 1.4;
                break;
            case "3A":
            case "THIRD_AC":
                base = 650;
                ratePerKm = 1.0;
                break;
            case "3E":
            case "AC_THREE_TIER_ECONOMY":
                base = 580;
                ratePerKm = 0.9;
                break;
            case "CC":
            case "AC_CHAIR_CAR":
                base = 450;
                ratePerKm = 0.8;
                break;
            case "EC":
            case "EXECUTIVE_CHAIR_CAR":
                base = 950;
                ratePerKm = 1.4;
                break;
            case "EA":
            case "EXECUTIVE_ANUBHUTI":
                base = 1100;
                ratePerKm = 1.6;
                break;
            case "SL":
            case "SLEEPER":
                base = 220;
                ratePerKm = 0.4;
                break;
            case "2S":
            case "SECOND_SITTING":
                base = 110;
                ratePerKm = 0.2;
                break;
            default:
                base = 500;
                ratePerKm = 0.7;
                break;
        }

        double calculated = base + (dist * ratePerKm);
        if ("VANDE_BHARAT".equalsIgnoreCase(trainType) || "RAJDHANI".equalsIgnoreCase(trainType) || "SHATABDI".equalsIgnoreCase(trainType)) {
            calculated *= 1.15;
        }
        return (int) Math.round(calculated);
    }
}
