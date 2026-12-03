package com.propertymanagement.billing.repository;

import com.propertymanagement.billing.domain.Receipt;
import com.propertymanagement.billing.domain.ReceiptStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {

	Page<Receipt> findAllByPropertyId(UUID propertyId, Pageable pageable);

	Page<Receipt> findAllByPropertyIdAndLeaseId(UUID propertyId, UUID leaseId, Pageable pageable);

	Page<Receipt> findAllByPropertyIdAndStatusAndUnappliedAmountGreaterThan(UUID propertyId,
			ReceiptStatus status, BigDecimal amount, Pageable pageable);

	Optional<Receipt> findByIdAndPropertyId(UUID id, UUID propertyId);

	Optional<Receipt> findByIdempotencyKey(String idempotencyKey);

	List<Receipt> findAllByLeaseIdAndStatusAndUnappliedAmountGreaterThanOrderByReceivedOnAscCreatedAtAsc(
			UUID leaseId, ReceiptStatus status, BigDecimal amount);

	List<Receipt> findAllByLeaseIdOrderByReceivedOnDescCreatedAtDesc(UUID leaseId);

	List<Receipt> findAllByPropertyIdAndStatusAndReceivedOnBetween(UUID propertyId, ReceiptStatus status,
			java.time.LocalDate from, java.time.LocalDate to);

	List<Receipt> findAllByPropertyIdAndStatusAndUnappliedAmountGreaterThan(UUID propertyId, ReceiptStatus status,
			BigDecimal amount);

	List<Receipt> findAllByPropertyIdAndMethodAndStatusAndReceivedOnBetween(UUID propertyId,
			com.propertymanagement.billing.domain.PaymentMethod method, ReceiptStatus status,
			java.time.LocalDate from, java.time.LocalDate to);
}
