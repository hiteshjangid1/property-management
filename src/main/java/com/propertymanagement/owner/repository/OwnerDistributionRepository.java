package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.OwnerDistribution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerDistributionRepository extends JpaRepository<OwnerDistribution, UUID> {

	List<OwnerDistribution> findAllByPayoutIdOrderByCreatedAtAsc(UUID payoutId);

	List<OwnerDistribution> findAllByOwnerIdAndPropertyIdOrderByCreatedAtDesc(UUID ownerId, UUID propertyId);

	Optional<OwnerDistribution> findByIdAndPropertyId(UUID id, UUID propertyId);
}
