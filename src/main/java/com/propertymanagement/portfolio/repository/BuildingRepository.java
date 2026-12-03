package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.Building;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BuildingRepository extends JpaRepository<Building, UUID> {

	List<Building> findAllByPropertyIdOrderByNameAsc(UUID propertyId);

	Optional<Building> findByIdAndPropertyId(UUID id, UUID propertyId);

	boolean existsByPropertyIdAndNameIgnoreCase(UUID propertyId, String name);

	boolean existsByPropertyIdAndNameIgnoreCaseAndIdNot(UUID propertyId, String name, UUID id);
}
