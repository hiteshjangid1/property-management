package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

	Page<Unit> findAllByPropertyId(UUID propertyId, Pageable pageable);

	Page<Unit> findAllByPropertyIdAndStatus(UUID propertyId, UnitStatus status, Pageable pageable);

	List<Unit> findAllByPropertyIdOrderByLabelAsc(UUID propertyId);

	Optional<Unit> findByIdAndPropertyId(UUID id, UUID propertyId);

	boolean existsByPropertyIdAndLabelIgnoreCase(UUID propertyId, String label);

	boolean existsByPropertyIdAndLabelIgnoreCaseAndIdNot(UUID propertyId, String label, UUID id);

	boolean existsByBuildingId(UUID buildingId);

	long countByPropertyIdAndStatus(UUID propertyId, UnitStatus status);
}
