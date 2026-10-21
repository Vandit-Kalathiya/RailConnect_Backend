package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "trains")
@Getter
@Setter
public class Train {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "train_number", length = 10, nullable = false, unique = true)
    private String trainNumber;

    @Column(name = "train_name", length = 255, nullable = false)
    private String trainName;

    @Column(name = "train_type", length = 50, nullable = false)
    private String trainType;

    @Column(name = "source_station_code", length = 10, nullable = false)
    private String sourceStationCode;

    @Column(name = "destination_station_code", length = 10, nullable = false)
    private String destinationStationCode;

    @Column(name = "runs_on_days", length = 50, nullable = false)
    private String runsOnDays;

    @Column(name = "active")
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "train", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("stopNumber ASC")
    private List<Schedule> schedules = new ArrayList<>();

    @OneToMany(mappedBy = "train", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<Coach> coaches = new ArrayList<>();

    public Train() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public Train(String id, String trainNumber, String trainName, String trainType, String sourceStationCode, String destinationStationCode, String runsOnDays) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.trainType = trainType;
        this.sourceStationCode = sourceStationCode;
        this.destinationStationCode = destinationStationCode;
        this.runsOnDays = runsOnDays;
        this.createdAt = Instant.now();
    }
}
