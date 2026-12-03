package com.propertymanagement.billing.repository;

import com.propertymanagement.billing.domain.Invoice;
import com.propertymanagement.billing.domain.InvoiceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

	Page<Invoice> findAllByPropertyId(UUID propertyId, Pageable pageable);

	Page<Invoice> findAllByPropertyIdAndLeaseId(UUID propertyId, UUID leaseId, Pageable pageable);

	Page<Invoice> findAllByPropertyIdAndStatus(UUID propertyId, InvoiceStatus status, Pageable pageable);

	Page<Invoice> findAllByPropertyIdAndLeaseIdAndStatus(UUID propertyId, UUID leaseId, InvoiceStatus status,
			Pageable pageable);

	Optional<Invoice> findByIdAndPropertyId(UUID id, UUID propertyId);

	boolean existsByRunKey(String runKey);

	List<Invoice> findAllByLeaseIdAndStatusInOrderByDueOnAscCreatedAtAsc(UUID leaseId,
			Collection<InvoiceStatus> statuses);

	List<Invoice> findAllByPropertyIdAndStatusIn(UUID propertyId, Collection<InvoiceStatus> statuses);

	List<Invoice> findAllByLeaseIdOrderByDueOnDesc(UUID leaseId);
}
