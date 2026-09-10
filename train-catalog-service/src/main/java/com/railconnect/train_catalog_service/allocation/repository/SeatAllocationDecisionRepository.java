package com.railconnect.train_catalog_service.allocation.repository;

import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationDecisionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatAllocationDecisionRepository extends JpaRepository<SeatAllocationDecisionEntity, String> {

    List<SeatAllocationDecisionEntity> findByAllocationId(String allocationId);
}
