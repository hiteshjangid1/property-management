package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.OwnerPayout;
import com.propertymanagement.owner.domain.PayoutStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerPayoutRepository extends JpaRepository<OwnerPayout, UUID> {

	List<OwnerPayout> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

	List<OwnerPayout> findAllByOwnerIdAndPropertyIdOrderByCreatedAtDesc(UUID ownerId, UUID propertyId);

	List<OwnerPayout> findAllByOwnerIdAndPaidOnBetweenOrderByPaidOnAsc(UUID ownerId, LocalDate from, LocalDate to);

	List<OwnerPayout> findAllByPropertyIdOrderByCreatedAtDesc(UUID propertyId);

	Optional<OwnerPayout> findByIdAndPropertyId(UUID id, UUID propertyId);

	Optional<OwnerPayout> findByIdAndOwnerId(UUID id, UUID ownerId);

	boolean existsByStatementId(UUID statementId);

	boolean existsByStatementIdAndStatus(UUID statementId, PayoutStatus status);
}
