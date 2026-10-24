package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.Station;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StationRepository extends JpaRepository<Station, String> {
    Optional<Station> findByCode(String code);
    Optional<Station> findByCodeIgnoreCase(String code);
    Optional<Station> findByNameIgnoreCase(String name);
    List<Station> findByCityIgnoreCase(String city);
}
