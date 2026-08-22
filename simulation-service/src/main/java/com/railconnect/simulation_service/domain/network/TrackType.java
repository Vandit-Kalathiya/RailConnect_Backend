package com.railconnect.simulation_service.domain.network;

public enum TrackType {
    SINGLE,
    DOUBLE,
    MULTIPLE,
    ELECTRIFIED_SINGLE,
    ELECTRIFIED_DOUBLE,
    YARD_SIDING;

    public boolean isElectrified() {
        return this == ELECTRIFIED_SINGLE || this == ELECTRIFIED_DOUBLE;
    }

    public boolean isDoubleTrack() {
        return this == DOUBLE || this == ELECTRIFIED_DOUBLE || this == MULTIPLE;
    }
}
