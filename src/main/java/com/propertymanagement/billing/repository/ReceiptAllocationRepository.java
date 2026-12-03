package com.propertymanagement.billing.repository;

import com.propertymanagement.billing.domain.ReceiptAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReceiptAllocationRepository extends JpaRepository<ReceiptAllocation, UUID> {

	List<ReceiptAllocation> findAllByReceiptIdOrderByCreatedAtAsc(UUID receiptId);

	List<ReceiptAllocation> findAllByInvoiceIdOrderByCreatedAtAsc(UUID invoiceId);

	List<ReceiptAllocation> findAllByReceiptIdAndReversedFalse(UUID receiptId);
}
