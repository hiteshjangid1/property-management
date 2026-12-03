package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.Ownership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OwnershipRepository extends JpaRepository<Ownership, UUID> {

	List<Ownership> findAllByPropertyIdOrderByEffectiveFromAsc(UUID propertyId);

	List<Ownership> findAllByOwnerIdOrderByEffectiveFromAsc(UUID ownerId);

	boolean existsByOwnerId(UUID ownerId);

	boolean existsByUnitId(UUID unitId);
}
