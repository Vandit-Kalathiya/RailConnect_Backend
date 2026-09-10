package com.railconnect.train_catalog_service.allocation.repository;

import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationAssignmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatAllocationAssignmentRepository extends JpaRepository<SeatAllocationAssignmentEntity, String> {

    List<SeatAllocationAssignmentEntity> findByAllocationId(String allocationId);

    List<SeatAllocationAssignmentEntity> findByPassengerId(String passengerId);
}
