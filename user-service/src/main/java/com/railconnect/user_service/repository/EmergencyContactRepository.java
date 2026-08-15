package com.railconnect.user_service.repository;

import com.railconnect.user_service.entity.EmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, String> {
    List<EmergencyContact> findByUserId(String userId);
    Optional<EmergencyContact> findByIdAndUserId(String id, String userId);
}
