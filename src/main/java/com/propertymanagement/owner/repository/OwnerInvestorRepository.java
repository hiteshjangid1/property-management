package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.OwnerInvestor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerInvestorRepository extends JpaRepository<OwnerInvestor, UUID> {

	List<OwnerInvestor> findAllByOwnerIdOrderByCreatedAtAsc(UUID ownerId);

	Optional<OwnerInvestor> findByIdAndOwnerId(UUID id, UUID ownerId);

	boolean existsByOwnerIdAndNameIgnoreCase(UUID ownerId, String name);
}
