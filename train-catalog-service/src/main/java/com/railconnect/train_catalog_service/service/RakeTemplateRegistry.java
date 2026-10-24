package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.CoachDto;
import com.railconnect.train_catalog_service.dto.RakeTemplateDto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class RakeTemplateRegistry {

    private final Map<String, RakeTemplateDto> templateMap = new LinkedHashMap<>();

    public RakeTemplateRegistry() {
        registerTemplates();
    }

    public List<RakeTemplateDto> getAllTemplates() {
        return new ArrayList<>(templateMap.values());
    }

    public RakeTemplateDto getTemplate(String code) {
        if (code == null) return null;
        return templateMap.get(code.toUpperCase());
    }

    public boolean hasTemplate(String code) {
        if (code == null) return false;
        return templateMap.containsKey(code.toUpperCase());
    }

    private void registerTemplates() {
        // 1. Vande Bharat 16-Car
        register(buildVandeBharat16());

        // 2. Vande Bharat 8-Car
        register(buildVandeBharat8());

        // 3. Rajdhani Express 22-Car (LHB)
        register(buildRajdhani22());

        // 4. Shatabdi Express 16-Car
        register(buildShatabdi16());

        // 5. Tejas Express 18-Car
        register(buildTejas18());

        // 6. Superfast Express 22-Car
        register(buildSuperfast22());

        // 7. Mail / Express 24-Car
        register(buildMailExpress24());

        // 8. Garib Rath 18-Car (All 3E)
        register(buildGaribRath18());

        // 9. Amrit Bharat 22-Car (Push-Pull SL + 2S)
        register(buildAmritBharat22());
    }

    private void register(RakeTemplateDto template) {
        templateMap.put(template.getCode().toUpperCase(), template);
    }

    private RakeTemplateDto buildVandeBharat16() {
        List<CoachDto> coaches = new ArrayList<>();
        // C1 to C7: CC (78 seats)
        for (int i = 1; i <= 7; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        // E1, E2: EC (52 seats)
        coaches.add(new CoachDto(null, null, "E1", "EC", 52));
        coaches.add(new CoachDto(null, null, "E2", "EC", 52));
        // C8 to C14: CC (78 seats)
        for (int i = 8; i <= 14; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        return createTemplate(
                "VANDE_BHARAT_16",
                "16-Car Vande Bharat Express",
                "VANDE_BHARAT",
                "Standard 16-car semi-high-speed trainset with 14 Chair Cars and 2 Executive Class Cars",
                coaches
        );
    }

    private RakeTemplateDto buildVandeBharat8() {
        List<CoachDto> coaches = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        coaches.add(new CoachDto(null, null, "E1", "EC", 52));
        for (int i = 4; i <= 7; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        return createTemplate(
                "VANDE_BHARAT_8",
                "8-Car Vande Bharat Mini",
                "VANDE_BHARAT",
                "Compact 8-car semi-high-speed trainset with 7 Chair Cars and 1 Executive Class Car",
                coaches
        );
    }

    private RakeTemplateDto buildRajdhani22() {
        List<CoachDto> coaches = new ArrayList<>();
        // H1: First AC (24 seats)
        coaches.add(new CoachDto(null, null, "H1", "1A", 24));
        // A1 to A5: 2A (54 seats)
        for (int i = 1; i <= 5; i++) {
            coaches.add(new CoachDto(null, null, "A" + i, "2A", 54));
        }
        // B1 to B12: 3A (72 seats)
        for (int i = 1; i <= 12; i++) {
            coaches.add(new CoachDto(null, null, "B" + i, "3A", 72));
        }
        return createTemplate(
                "RAJDHANI_LHB_22",
                "Rajdhani Express LHB 22-Car",
                "RAJDHANI",
                "Premier LHB all-AC rake with 1 First AC, 5 Second AC, and 12 Third AC coaches",
                coaches
        );
    }

    private RakeTemplateDto buildShatabdi16() {
        List<CoachDto> coaches = new ArrayList<>();
        coaches.add(new CoachDto(null, null, "E1", "EC", 52));
        coaches.add(new CoachDto(null, null, "E2", "EC", 52));
        for (int i = 1; i <= 12; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        return createTemplate(
                "SHATABDI_16",
                "Shatabdi Express 16-Car",
                "SHATABDI",
                "Daytime intercity express with 2 Executive Class and 12 AC Chair Cars",
                coaches
        );
    }

    private RakeTemplateDto buildTejas18() {
        List<CoachDto> coaches = new ArrayList<>();
        coaches.add(new CoachDto(null, null, "EA1", "EC", 56));
        coaches.add(new CoachDto(null, null, "EA2", "EC", 56));
        for (int i = 1; i <= 14; i++) {
            coaches.add(new CoachDto(null, null, "C" + i, "CC", 78));
        }
        return createTemplate(
                "TEJAS_18",
                "Tejas Smart Express 18-Car",
                "TEJAS",
                "High-speed modern rake with 2 Executive Anubhuti and 14 Smart Chair Cars",
                coaches
        );
    }

    private RakeTemplateDto buildSuperfast22() {
        List<CoachDto> coaches = new ArrayList<>();
        // A1, A2: 2A (54 seats)
        coaches.add(new CoachDto(null, null, "A1", "2A", 54));
        coaches.add(new CoachDto(null, null, "A2", "2A", 54));
        // B1 to B6: 3A (72 seats)
        for (int i = 1; i <= 6; i++) {
            coaches.add(new CoachDto(null, null, "B" + i, "3A", 72));
        }
        // S1 to S10: Sleeper (72 seats)
        for (int i = 1; i <= 10; i++) {
            coaches.add(new CoachDto(null, null, "S" + i, "SL", 72));
        }
        // GS1, GS2: Second Sitting (108 seats)
        coaches.add(new CoachDto(null, null, "GS1", "2S", 108));
        coaches.add(new CoachDto(null, null, "GS2", "2S", 108));
        return createTemplate(
                "SUPERFAST_22",
                "Superfast LHB 22-Car",
                "SUPERFAST",
                "High-capacity mixed rake with 2A, 3A, Sleeper, and General 2S coaches",
                coaches
        );
    }

    private RakeTemplateDto buildMailExpress24() {
        List<CoachDto> coaches = new ArrayList<>();
        coaches.add(new CoachDto(null, null, "A1", "2A", 54));
        for (int i = 1; i <= 4; i++) {
            coaches.add(new CoachDto(null, null, "B" + i, "3A", 72));
        }
        for (int i = 1; i <= 12; i++) {
            coaches.add(new CoachDto(null, null, "S" + i, "SL", 72));
        }
        for (int i = 1; i <= 4; i++) {
            coaches.add(new CoachDto(null, null, "GS" + i, "2S", 108));
        }
        return createTemplate(
                "MAIL_EXPRESS_24",
                "Mail / Express 24-Car Rake",
                "EXPRESS",
                "Standard Indian Railways long-distance 24-car rake with maximum sleeper and unreserved accommodation",
                coaches
        );
    }

    private RakeTemplateDto buildGaribRath18() {
        List<CoachDto> coaches = new ArrayList<>();
        for (int i = 1; i <= 16; i++) {
            coaches.add(new CoachDto(null, null, "G" + i, "3E", 78));
        }
        return createTemplate(
                "GARIB_RATH_18",
                "Garib Rath AC 3-Tier Economy 18-Car",
                "GARIB_RATH",
                "Affordable AC express with 16 high-density 3E coaches",
                coaches
        );
    }

    private RakeTemplateDto buildAmritBharat22() {
        List<CoachDto> coaches = new ArrayList<>();
        // S1 to S12: Sleeper non-AC
        for (int i = 1; i <= 12; i++) {
            coaches.add(new CoachDto(null, null, "S" + i, "SL", 72));
        }
        // GS1 to GS8: General 2S
        for (int i = 1; i <= 8; i++) {
            coaches.add(new CoachDto(null, null, "GS" + i, "2S", 108));
        }
        return createTemplate(
                "AMRIT_BHARAT_22",
                "Amrit Bharat Push-Pull Express 22-Car",
                "AMRIT_BHARAT",
                "Non-AC push-pull superfast rake dedicated to high passenger volume with Sleeper and 2S coaches",
                coaches
        );
    }

    private RakeTemplateDto createTemplate(String code, String name, String trainType, String description, List<CoachDto> coaches) {
        int totalSeats = coaches.stream().mapToInt(CoachDto::getTotalSeats).sum();
        List<String> travelClasses = coaches.stream()
                .map(CoachDto::getTravelClass)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        Map<String, Integer> seatsByClass = coaches.stream()
                .collect(Collectors.groupingBy(CoachDto::getTravelClass, LinkedHashMap::new, Collectors.summingInt(CoachDto::getTotalSeats)));

        return RakeTemplateDto.builder()
                .code(code)
                .name(name)
                .trainType(trainType)
                .description(description)
                .totalCoaches(coaches.size())
                .totalCapacity(totalSeats)
                .travelClasses(travelClasses)
                .seatsByClass(seatsByClass)
                .coaches(Collections.unmodifiableList(coaches))
                .build();
    }
}
