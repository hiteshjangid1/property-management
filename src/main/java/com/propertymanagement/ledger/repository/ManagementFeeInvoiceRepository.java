package com.propertymanagement.ledger.repository;

import com.propertymanagement.ledger.domain.ManagementFeeInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ManagementFeeInvoiceRepository extends JpaRepository<ManagementFeeInvoice, UUID> {

	List<ManagementFeeInvoice> findAllByPropertyIdOrderByIssuedOnDesc(UUID propertyId);

	List<ManagementFeeInvoice> findAllByPropertyIdAndIssuedOnBetweenOrderByIssuedOnAsc(
			UUID propertyId, LocalDate from, LocalDate to);

	Optional<ManagementFeeInvoice> findByIdAndPropertyId(UUID id, UUID propertyId);

	boolean existsByPropertyIdAndPeriodLabelAndOwnerId(UUID propertyId, String periodLabel, UUID ownerId);

	boolean existsByPropertyIdAndPeriodLabelAndOwnerIdIsNull(UUID propertyId, String periodLabel);
}
