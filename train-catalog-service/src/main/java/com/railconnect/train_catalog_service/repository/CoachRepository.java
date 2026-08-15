package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.Coach;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CoachRepository extends JpaRepository<Coach, String> {
    List<Coach> findByTrainId(String trainId);
    List<Coach> findByTrainIdAndTravelClass(String trainId, String travelClass);
}
