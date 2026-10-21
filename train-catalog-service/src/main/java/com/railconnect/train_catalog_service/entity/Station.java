package com.railconnect.train_catalog_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stations")
@Getter
@Setter
public class Station {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "code", length = 10, nullable = false, unique = true)
    private String code;

    @Column(name = "name", length = 255, nullable = false)
    private String name;

    @Column(name = "city", length = 100, nullable = false)
    private String city;

    @Column(name = "state", length = 100, nullable = false)
    private String state;

    @Column(name = "zone", length = 50)
    private String zone;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Station() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public Station(String id, String code, String name, String city, String state, String zone) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.code = code;
        this.name = name;
        this.city = city;
        this.state = state;
        this.zone = zone;
        this.createdAt = Instant.now();
    }
}
