package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "schedules")
@Getter
@Setter
public class Schedule {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "train_id", nullable = false)
    private Train train;

    @Column(name = "station_code", length = 10, nullable = false)
    private String stationCode;

    @Column(name = "stop_number", nullable = false)
    private int stopNumber;

    @Column(name = "arrival_time", length = 10)
    private String arrivalTime;

    @Column(name = "departure_time", length = 10)
    private String departureTime;

    @Column(name = "distance_km", nullable = false)
    private int distanceKm;

    @Column(name = "day_number")
    private int dayNumber = 1;

    public Schedule() {
        this.id = UUID.randomUUID().toString();
    }

    public Schedule(String id, Train train, String stationCode, int stopNumber, String arrivalTime, String departureTime, int distanceKm, int dayNumber) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.train = train;
        this.stationCode = stationCode;
        this.stopNumber = stopNumber;
        this.arrivalTime = arrivalTime;
        this.departureTime = departureTime;
        this.distanceKm = distanceKm;
        this.dayNumber = dayNumber;
    }
}
