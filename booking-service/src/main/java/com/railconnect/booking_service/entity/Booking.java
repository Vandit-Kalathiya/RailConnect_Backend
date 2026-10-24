package com.railconnect.booking_service.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @Column(name = "pnr", length = 20, nullable = false, unique = true)
    private String pnr;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "train_id", length = 36, nullable = false)
    private String trainId;

    @Column(name = "train_number", length = 10, nullable = false)
    private String trainNumber;

    @Column(name = "train_name", length = 255, nullable = false)
    private String trainName;

    @Column(name = "origin_station_code", length = 10, nullable = false)
    private String originStationCode;

    @Column(name = "destination_station_code", length = 10, nullable = false)
    private String destinationStationCode;

    @Column(name = "travel_date", nullable = false)
    private LocalDate travelDate;

    @Column(name = "travel_class", length = 20, nullable = false)
    private String travelClass;

    @Column(name = "quota", length = 30)
    @Builder.Default
    private String quota = "GENERAL";

    @Column(name = "total_fare", precision = 10, scale = 2, nullable = false)
    private BigDecimal totalFare;

    @Column(name = "status", length = 30, nullable = false)
    private String status; // "INITIATED", "HELD", "CONFIRMED", "RAC", "WAITLISTED", "CANCELLED", "EXPIRED", "PAYMENT_FAILED"

    @Column(name = "hold_reference", length = 50)
    private String holdReference;

    @Column(name = "departure_time", length = 20)
    private String departureTime;

    @Column(name = "departure_alert_sent")
    @Builder.Default
    private Boolean departureAlertSent = false;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BookingPassenger> passengers = new ArrayList<>();

    public Booking(String id, String pnr, String userId, String trainId, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String travelClass, String quota, BigDecimal totalFare, String status) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.pnr = pnr;
        this.userId = userId;
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.originStationCode = originStationCode;
        this.destinationStationCode = destinationStationCode;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.quota = quota != null ? quota : "GENERAL";
        this.totalFare = totalFare;
        this.status = status;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
        this.passengers = new ArrayList<>();
    }
}
