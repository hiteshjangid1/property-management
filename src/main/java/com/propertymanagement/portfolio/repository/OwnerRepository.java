package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.Owner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OwnerRepository extends JpaRepository<Owner, UUID> {

	Page<Owner> findAllByLegalNameContainingIgnoreCase(String legalName, Pageable pageable);

	Optional<Owner> findByUserId(UUID userId);
}
