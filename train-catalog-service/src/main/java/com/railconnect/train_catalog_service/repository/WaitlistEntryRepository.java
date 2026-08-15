package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.WaitlistEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, String> {
    List<WaitlistEntry> findByPnr(String pnr);
    List<WaitlistEntry> findByTrainIdAndTravelDateAndTravelClassAndEntryTypeAndStatusOrderByPositionAsc(
            String trainId, LocalDate travelDate, String travelClass, String entryType, String status);
    Optional<WaitlistEntry> findTopByTrainIdAndTravelDateAndTravelClassAndEntryTypeAndStatusOrderByPositionAsc(
            String trainId, LocalDate travelDate, String travelClass, String entryType, String status);
}
