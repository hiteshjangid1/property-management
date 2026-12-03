package com.propertymanagement.portfolio.repository;

import com.propertymanagement.portfolio.domain.FeeAgreement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeeAgreementRepository extends JpaRepository<FeeAgreement, UUID> {

	List<FeeAgreement> findAllByPropertyIdOrderByEffectiveFromDesc(UUID propertyId);

	Optional<FeeAgreement> findByIdAndPropertyId(UUID id, UUID propertyId);
}
