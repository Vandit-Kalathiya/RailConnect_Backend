package com.railconnect.booking_service.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "booking_passengers")
@Getter
@Setter
@NoArgsConstructor
@Builder
public class BookingPassenger {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "full_name", length = 255, nullable = false)
    private String fullName;

    @Column(name = "age", nullable = false)
    private int age;

    @Column(name = "gender", length = 20, nullable = false)
    private String gender;

    @Column(name = "berth_preference", length = 30)
    private String berthPreference;

    @Column(name = "allocated_seat", length = 20)
    private String allocatedSeat;

    @Column(name = "status", length = 30, nullable = false)
    private String status; // "CONFIRMED", "RAC", "WAITLISTED", "CANCELLED"

    public BookingPassenger(String id, Booking booking, String fullName, int age, String gender, String berthPreference, String allocatedSeat, String status) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.booking = booking;
        this.fullName = fullName;
        this.age = age;
        this.gender = gender;
        this.berthPreference = berthPreference;
        this.allocatedSeat = allocatedSeat;
        this.status = status;
    }
}
