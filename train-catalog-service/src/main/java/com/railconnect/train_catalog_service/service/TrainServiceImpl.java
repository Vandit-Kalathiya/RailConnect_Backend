package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.CoachDto;
import com.railconnect.train_catalog_service.dto.CreateFullTrainRequest;
import com.railconnect.train_catalog_service.dto.FullTrainResponse;
import com.railconnect.train_catalog_service.dto.RakeTemplateDto;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.entity.Schedule;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.entity.Station;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.ScheduleRepository;
import com.railconnect.train_catalog_service.repository.StationRepository;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final RakeTemplateRegistry rakeTemplateRegistry;
    private final StationRepository stationRepository;

    public TrainServiceImpl(TrainRepository trainRepository,
                            ScheduleRepository scheduleRepository,
                            CoachRepository coachRepository,
                            InventoryRepository inventoryRepository,
                            InventoryService inventoryService,
                            RakeTemplateRegistry rakeTemplateRegistry,
                            StationRepository stationRepository) {
        this.trainRepository = trainRepository;
        this.scheduleRepository = scheduleRepository;
        this.coachRepository = coachRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryService = inventoryService;
        this.rakeTemplateRegistry = rakeTemplateRegistry;
        this.stationRepository = stationRepository;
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

        String normOrigin = resolveStationCode(origin);
        String normDest = resolveStationCode(destination);

        List<Train> trains = trainRepository.findTrainsBetweenStations(normOrigin, normDest);
        List<TrainSearchResponse> results = new ArrayList<>();

        for (Train train : trains) {
            List<Schedule> schedules = scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId());
            Schedule originSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(normOrigin))
                    .findFirst().orElse(null);
            Schedule destSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(normDest))
                    .findFirst().orElse(null);

            // Fallback for direct trains whose schedules were not individually populated
            if (originSchedule == null && train.getSourceStationCode() != null && train.getSourceStationCode().equalsIgnoreCase(normOrigin)) {
                originSchedule = new Schedule(UUID.randomUUID().toString(), train, normOrigin, 1, null, "06:00", 0, 1);
            }
            if (destSchedule == null && train.getDestinationStationCode() != null && train.getDestinationStationCode().equalsIgnoreCase(normDest)) {
                int dist = originSchedule != null && originSchedule.getDistanceKm() > 0 ? originSchedule.getDistanceKm() + 500 : 500;
                originSchedule = originSchedule != null ? originSchedule : new Schedule(UUID.randomUUID().toString(), train, normOrigin, 1, null, "06:00", 0, 1);
                destSchedule = new Schedule(UUID.randomUUID().toString(), train, normDest, 2, "14:00", null, dist, 1);
            }

            if (originSchedule != null && destSchedule != null && originSchedule.getStopNumber() < destSchedule.getStopNumber()) {
                int distanceKm = Math.max(0, (destSchedule.getDistanceKm() - originSchedule.getDistanceKm()));
                int durationMinutes = calculateDurationMinutes(originSchedule, destSchedule);

                List<Coach> coaches = coachRepository.findByTrainId(train.getId());
                Set<String> travelClasses = coaches.stream()
                        .map(Coach::getTravelClass)
                        .collect(Collectors.toSet());

                if (travelClasses.isEmpty()) {
                    travelClasses = resolveDefaultClassesForTrainType(train.getTrainType());
                }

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
                        normOrigin,
                        normDest,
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

    private String resolveStationCode(String input) {
        if (input == null || input.isBlank()) return "";
        String trimmed = input.trim();
        Optional<Station> byCode = stationRepository.findByCodeIgnoreCase(trimmed);
        if (byCode.isPresent()) return byCode.get().getCode();
        Optional<Station> byName = stationRepository.findByNameIgnoreCase(trimmed);
        if (byName.isPresent()) return byName.get().getCode();
        List<Station> byCity = stationRepository.findByCityIgnoreCase(trimmed);
        if (!byCity.isEmpty()) return byCity.get(0).getCode();
        return trimmed.toUpperCase();
    }

    private Set<String> resolveDefaultClassesForTrainType(String trainType) {
        String type = trainType != null ? trainType.toUpperCase() : "EXPRESS";
        if (type.contains("VANDE_BHARAT") || type.contains("SHATABDI")) {
            return Set.of("CC", "EC");
        } else if (type.contains("RAJDHANI") || type.contains("TEJAS")) {
            return Set.of("3A", "2A", "1A");
        } else if (type.contains("GARIB_RATH")) {
            return Set.of("3E", "CC");
        } else {
            return Set.of("SL", "3A", "2A", "2S");
        }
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
    @Transactional(readOnly = true)
    public List<CoachDto> getTrainCoaches(String trainId) {
        if (!trainRepository.existsById(trainId)) {
            throw new ResourceNotFoundException("Train", "id", trainId);
        }
        return coachRepository.findByTrainId(trainId).stream()
                .map(c -> new CoachDto(c.getId(), trainId, c.getCoachNumber(), c.getTravelClass(), c.getTotalSeats()))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    @CacheEvict(value = {"trains", "train_schedules", "trains_all"}, allEntries = true)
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
    @CacheEvict(value = {"trains", "train_schedules", "trains_all"}, allEntries = true)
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
    @CacheEvict(value = {"train_schedules", "trains_all"}, allEntries = true)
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

    // =========================================================================
    // Production End-to-End Train & Rake Operations
    // =========================================================================

    @Override
    @Transactional
    @CacheEvict(value = {"trains", "train_schedules", "trains_all"}, allEntries = true)
    public FullTrainResponse createFullTrain(CreateFullTrainRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("CreateFullTrainRequest must not be null");
        }
        if (request.getTrainNumber() == null || request.getTrainNumber().isBlank()) {
            throw new IllegalArgumentException("Train number is required");
        }
        if (request.getSourceStationCode() == null || request.getDestinationStationCode() == null) {
            throw new IllegalArgumentException("Source and Destination station codes are required");
        }

        // 1. Build and save base Train
        String trainNumber = request.getTrainNumber().trim();
        String trainType = request.getTrainType() != null ? request.getTrainType().trim().toUpperCase() : "EXPRESS";
        String days = request.getRunsOnDays() != null && !request.getRunsOnDays().isBlank() ? request.getRunsOnDays().trim() : "MON,TUE,WED,THU,FRI,SAT,SUN";

        TrainDto trainDto = TrainDto.builder()
                .trainNumber(trainNumber)
                .trainName(request.getTrainName() != null ? request.getTrainName().trim() : ("Train " + trainNumber))
                .trainType(trainType)
                .sourceStationCode(request.getSourceStationCode().trim().toUpperCase())
                .destinationStationCode(request.getDestinationStationCode().trim().toUpperCase())
                .runsOnDays(days)
                .active(request.isActive())
                .build();

        TrainDto savedTrain = createOrUpdateTrain(trainDto);

        // 2. Resolve & save Schedules
        List<ScheduleDto> savedSchedules;
        if (request.getSchedules() != null && !request.getSchedules().isEmpty()) {
            savedSchedules = saveTrainSchedules(savedTrain.getId(), request.getSchedules());
        } else {
            List<ScheduleDto> defaultSchedules = List.of(
                    new ScheduleDto(null, savedTrain.getSourceStationCode(), 1, null, "06:00", 0, 1),
                    new ScheduleDto(null, savedTrain.getDestinationStationCode(), 2, "12:00", null, 350, 1)
            );
            savedSchedules = saveTrainSchedules(savedTrain.getId(), defaultSchedules);
        }

        // 3. Resolve & save Coaches
        List<CoachDto> coachesToSave = new ArrayList<>();
        if (request.getRakeTemplate() != null && !request.getRakeTemplate().isBlank()) {
            RakeTemplateDto template = rakeTemplateRegistry.getTemplate(request.getRakeTemplate());
            if (template != null) {
                coachesToSave = template.getCoaches();
            }
        }

        if (coachesToSave.isEmpty() && request.getCoaches() != null && !request.getCoaches().isEmpty()) {
            coachesToSave = request.getCoaches();
        }

        if (coachesToSave.isEmpty()) {
            String defaultTemplateCode = inferTemplateCode(trainType);
            RakeTemplateDto template = rakeTemplateRegistry.getTemplate(defaultTemplateCode);
            if (template != null) {
                coachesToSave = template.getCoaches();
            }
        }

        List<CoachDto> savedCoaches = saveTrainCoaches(savedTrain.getId(), coachesToSave);

        // 4. Generate rolling inventory
        int inventoryDays = Math.min(120, Math.max(1, request.getInventoryDays() > 0 ? request.getInventoryDays() : 30));
        generateRollingInventory(savedTrain.getId(), inventoryDays);

        // 5. Calculate capacities
        int totalCapacity = savedCoaches.stream().mapToInt(CoachDto::getTotalSeats).sum();
        Map<String, Integer> capacityByClass = savedCoaches.stream()
                .collect(Collectors.groupingBy(CoachDto::getTravelClass, LinkedHashMap::new, Collectors.summingInt(CoachDto::getTotalSeats)));

        // 6. Automated Return Train Pair (Optional)
        TrainDto savedReturnTrain = null;
        if (request.isCreateReturnTrain()) {
            savedReturnTrain = generateReturnTrainPair(savedTrain, savedSchedules, coachesToSave, inventoryDays, request);
        }

        savedTrain.setSchedules(savedSchedules);

        String message = String.format("Train %s (%s) created successfully with %d stops, %d coaches, %d total seats capacity, and rolling inventory for %d days.",
                savedTrain.getTrainNumber(), savedTrain.getTrainName(), savedSchedules.size(), savedCoaches.size(), totalCapacity, inventoryDays);

        if (savedReturnTrain != null) {
            message += String.format(" Return train %s (%s) was also automatically generated and configured.",
                    savedReturnTrain.getTrainNumber(), savedReturnTrain.getTrainName());
        }

        return FullTrainResponse.builder()
                .train(savedTrain)
                .coaches(savedCoaches)
                .schedules(savedSchedules)
                .totalCoaches(savedCoaches.size())
                .totalCapacity(totalCapacity)
                .capacityByClass(capacityByClass)
                .inventoriesGeneratedDays(inventoryDays)
                .returnTrain(savedReturnTrain)
                .statusMessage(message)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public FullTrainResponse getFullTrain(String idOrNumber) {
        Train train = trainRepository.findById(idOrNumber)
                .or(() -> trainRepository.findByTrainNumber(idOrNumber))
                .orElseThrow(() -> new ResourceNotFoundException("Train", "idOrNumber", idOrNumber));

        TrainDto trainDto = mapToDto(train);
        List<CoachDto> coaches = getTrainCoaches(train.getId());
        List<ScheduleDto> schedules = trainDto.getSchedules();

        int totalSeats = coaches.stream().mapToInt(CoachDto::getTotalSeats).sum();
        Map<String, Integer> capacityByClass = coaches.stream()
                .collect(Collectors.groupingBy(CoachDto::getTravelClass, LinkedHashMap::new, Collectors.summingInt(CoachDto::getTotalSeats)));

        return FullTrainResponse.builder()
                .train(trainDto)
                .coaches(coaches)
                .schedules(schedules)
                .totalCoaches(coaches.size())
                .totalCapacity(totalSeats)
                .capacityByClass(capacityByClass)
                .inventoriesGeneratedDays(0)
                .statusMessage("Train details retrieved successfully")
                .build();
    }

    @Override
    public List<RakeTemplateDto> getRakeTemplates() {
        return rakeTemplateRegistry.getAllTemplates();
    }

    @Override
    public RakeTemplateDto getRakeTemplate(String code) {
        RakeTemplateDto template = rakeTemplateRegistry.getTemplate(code);
        if (template == null) {
            throw new ResourceNotFoundException("RakeTemplate", "code", code);
        }
        return template;
    }

    @Override
    @Transactional
    public List<CoachDto> applyRakeTemplate(String trainId, String templateCode) {
        RakeTemplateDto template = getRakeTemplate(templateCode);
        return saveTrainCoaches(trainId, template.getCoaches());
    }

    @Override
    @Transactional
    @CacheEvict(value = {"trains", "train_schedules", "trains_all"}, allEntries = true)
    public void deleteTrain(String trainId) {
        Train train = trainRepository.findById(trainId)
                .or(() -> trainRepository.findByTrainNumber(trainId))
                .orElseThrow(() -> new ResourceNotFoundException("Train", "trainId", trainId));

        coachRepository.deleteAll(coachRepository.findByTrainId(train.getId()));
        scheduleRepository.deleteAll(scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId()));
        inventoryRepository.deleteAll(inventoryRepository.findByTrainId(train.getId()));
        trainRepository.delete(train);
    }

    private TrainDto generateReturnTrainPair(TrainDto primaryTrain, List<ScheduleDto> primarySchedules, List<CoachDto> coaches, int inventoryDays, CreateFullTrainRequest request) {
        String returnNumber = (request.getReturnTrainNumber() != null && !request.getReturnTrainNumber().isBlank())
                ? request.getReturnTrainNumber().trim()
                : generateReturnTrainNumber(primaryTrain.getTrainNumber());

        String returnName = (request.getReturnTrainName() != null && !request.getReturnTrainName().isBlank())
                ? request.getReturnTrainName().trim()
                : (primaryTrain.getDestinationStationCode() + " - " + primaryTrain.getSourceStationCode() + " " + primaryTrain.getTrainType());

        String returnDays = (request.getReturnRunsOnDays() != null && !request.getReturnRunsOnDays().isBlank())
                ? request.getReturnRunsOnDays().trim()
                : primaryTrain.getRunsOnDays();

        TrainDto returnTrainDto = TrainDto.builder()
                .trainNumber(returnNumber)
                .trainName(returnName)
                .trainType(primaryTrain.getTrainType())
                .sourceStationCode(primaryTrain.getDestinationStationCode())
                .destinationStationCode(primaryTrain.getSourceStationCode())
                .runsOnDays(returnDays)
                .active(primaryTrain.isActive())
                .build();

        TrainDto savedReturnTrain = createOrUpdateTrain(returnTrainDto);

        // Invert schedules
        List<ScheduleDto> returnSchedules = new ArrayList<>();
        if (primarySchedules != null && !primarySchedules.isEmpty()) {
            int maxDist = primarySchedules.stream().mapToInt(ScheduleDto::getDistanceKm).max().orElse(0);
            int n = primarySchedules.size();
            LocalTime baseDep = (request.getReturnDepartureTime() != null && !request.getReturnDepartureTime().isBlank())
                    ? parseTimeSafe(request.getReturnDepartureTime())
                    : LocalTime.of(15, 0);
            if (baseDep == null) baseDep = LocalTime.of(15, 0);

            LocalTime currentClock = baseDep;
            for (int i = n - 1; i >= 0; i--) {
                ScheduleDto orig = primarySchedules.get(i);
                int seq = n - i;
                int dist = Math.max(0, maxDist - orig.getDistanceKm());

                boolean isOrigin = (i == n - 1);
                boolean isDest = (i == 0);

                String arr = null;
                String dep = null;

                if (isOrigin) {
                    dep = String.format("%02d:%02d", currentClock.getHour(), currentClock.getMinute());
                } else if (isDest) {
                    currentClock = currentClock.plusHours(1);
                    arr = String.format("%02d:%02d", currentClock.getHour(), currentClock.getMinute());
                } else {
                    currentClock = currentClock.plusMinutes(45);
                    arr = String.format("%02d:%02d", currentClock.getHour(), currentClock.getMinute());
                    currentClock = currentClock.plusMinutes(5);
                    dep = String.format("%02d:%02d", currentClock.getHour(), currentClock.getMinute());
                }

                returnSchedules.add(new ScheduleDto(null, orig.getStationCode(), seq, arr, dep, dist, 1));
            }
        }

        saveTrainSchedules(savedReturnTrain.getId(), returnSchedules);
        saveTrainCoaches(savedReturnTrain.getId(), coaches);
        generateRollingInventory(savedReturnTrain.getId(), inventoryDays);

        savedReturnTrain.setSchedules(returnSchedules);
        return savedReturnTrain;
    }

    private String generateReturnTrainNumber(String num) {
        try {
            int n = Integer.parseInt(num);
            return String.valueOf(n % 2 == 1 ? n + 1 : n - 1);
        } catch (Exception e) {
            return num + "R";
        }
    }

    private String inferTemplateCode(String trainType) {
        if (trainType == null) return "SUPERFAST_22";
        String upper = trainType.toUpperCase();
        if (upper.contains("VANDE")) return "VANDE_BHARAT_16";
        if (upper.contains("RAJDHANI")) return "RAJDHANI_LHB_22";
        if (upper.contains("SHATABDI")) return "SHATABDI_16";
        if (upper.contains("TEJAS")) return "TEJAS_18";
        if (upper.contains("GARIB")) return "GARIB_RATH_18";
        if (upper.contains("AMRIT")) return "AMRIT_BHARAT_22";
        if (upper.contains("MAIL")) return "MAIL_EXPRESS_24";
        return "SUPERFAST_22";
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
