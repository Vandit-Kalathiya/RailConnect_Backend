package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, String> {

    Optional<Inventory> findByTrainIdAndTravelDateAndTravelClass(String trainId, LocalDate travelDate, String travelClass);

    java.util.List<Inventory> findByTrainId(String trainId);
    void deleteByTrainId(String trainId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.train.id = :trainId AND i.travelDate = :travelDate AND i.travelClass = :travelClass")
    Optional<Inventory> findForUpdate(@Param("trainId") String trainId,
                                      @Param("travelDate") LocalDate travelDate,
                                      @Param("travelClass") String travelClass);
}
