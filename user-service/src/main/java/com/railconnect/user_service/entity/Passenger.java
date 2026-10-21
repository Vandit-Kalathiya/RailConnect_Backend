package com.railconnect.user_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "passengers")
@Getter
@Setter
public class Passenger {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "full_name", length = 255, nullable = false)
    private String fullName;

    @Column(name = "age", nullable = false)
    private int age;

    @Column(name = "gender", length = 20, nullable = false)
    private String gender;

    @Column(name = "berth_preference", length = 30)
    private String berthPreference;

    @Column(name = "food_preference", length = 30)
    private String foodPreference;

    @Column(name = "senior_citizen")
    private boolean seniorCitizen = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Passenger() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public Passenger(String id, User user, String fullName, int age, String gender) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.user = user;
        this.fullName = fullName;
        this.age = age;
        this.gender = gender;
        this.seniorCitizen = age >= 60;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public void setAge(int age) {
        this.age = age;
        this.seniorCitizen = age >= 60;
    }
}
