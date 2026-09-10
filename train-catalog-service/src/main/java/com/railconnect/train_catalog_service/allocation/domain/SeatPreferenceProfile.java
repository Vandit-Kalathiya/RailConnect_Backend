package com.railconnect.train_catalog_service.allocation.domain;

import java.util.Collections;
import java.util.Set;

public record SeatPreferenceProfile(
    BerthTypePreference berthType,
    PositionPreference position,
    String nearPassengerId,
    Set<UndesirableCharacteristic> avoid,
    PreferenceStrength berthStrength,
    PreferenceStrength positionStrength
) {
    public static SeatPreferenceProfile defaultProfile() {
        return new SeatPreferenceProfile(
            BerthTypePreference.NO_PREFERENCE,
            PositionPreference.NO_PREFERENCE,
            null,
            Collections.emptySet(),
            PreferenceStrength.SOFT,
            PreferenceStrength.SOFT
        );
    }
}
