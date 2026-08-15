package com.railconnect.user_service.repository;

import com.railconnect.user_service.entity.Passenger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PassengerRepository extends JpaRepository<Passenger, String> {
    List<Passenger> findByUserId(String userId);
    Optional<Passenger> findByIdAndUserId(String id, String userId);
}
