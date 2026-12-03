package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.OwnerStatement;
import com.propertymanagement.owner.domain.StatementStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerStatementRepository extends JpaRepository<OwnerStatement, UUID> {

	List<OwnerStatement> findAllByOwnerIdOrderByPeriodStartDesc(UUID ownerId);

	List<OwnerStatement> findAllByOwnerIdAndPropertyIdOrderByPeriodStartDesc(UUID ownerId, UUID propertyId);

	List<OwnerStatement> findAllByOwnerIdAndFyLabelOrderByPeriodStartAsc(UUID ownerId, String fyLabel);

	List<OwnerStatement> findAllByPropertyIdAndFyLabelOrderByPeriodStartAsc(UUID propertyId, String fyLabel);

	List<OwnerStatement> findAllByOwnerIdAndStatusOrderByPeriodStartDesc(UUID ownerId, StatementStatus status);

	Optional<OwnerStatement> findByIdAndOwnerId(UUID id, UUID ownerId);

	Optional<OwnerStatement> findByIdAndPropertyId(UUID id, UUID propertyId);

	Optional<OwnerStatement> findByOwnerIdAndPropertyIdAndPeriodStartAndPeriodEnd(UUID ownerId, UUID propertyId,
			LocalDate periodStart, LocalDate periodEnd);
}
