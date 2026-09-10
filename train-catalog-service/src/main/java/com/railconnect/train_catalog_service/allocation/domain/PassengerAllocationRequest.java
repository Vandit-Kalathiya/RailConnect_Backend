package com.railconnect.train_catalog_service.allocation.domain;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PassengerAllocationRequest(
    @NotBlank(message = "Passenger ID cannot be blank")
    String passengerId,

    @NotBlank(message = "Passenger name cannot be blank")
    String fullName,

    @Min(value = 0, message = "Age cannot be negative")
    @Max(value = 125, message = "Age must be valid")
    int age,

    String gender,

    @NotNull(message = "Passenger type cannot be null")
    PassengerType type,

    AccessibilityRequirement accessibilityRequirement,

    @NotNull(message = "Seat preference profile cannot be null")
    SeatPreferenceProfile preferences
) {
    public static PassengerAllocationRequest create(
        String passengerId,
        String fullName,
        int age,
        String gender,
        BerthTypePreference berthType,
        PositionPreference position
    ) {
        PassengerType pType = age >= 60 ? PassengerType.SENIOR : (age < 12 ? PassengerType.CHILD : PassengerType.ADULT);
        SeatPreferenceProfile prefs = new SeatPreferenceProfile(
            berthType != null ? berthType : BerthTypePreference.NO_PREFERENCE,
            position != null ? position : PositionPreference.NO_PREFERENCE,
            null,
            java.util.Collections.emptySet(),
            PreferenceStrength.STRONG,
            PreferenceStrength.SOFT
        );
        return new PassengerAllocationRequest(
            passengerId,
            fullName,
            age,
            gender,
            pType,
            AccessibilityRequirement.NONE,
            prefs
        );
    }
}
