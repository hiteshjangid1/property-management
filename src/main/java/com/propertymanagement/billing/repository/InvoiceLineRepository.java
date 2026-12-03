package com.propertymanagement.billing.repository;

import com.propertymanagement.billing.domain.ChargeType;
import com.propertymanagement.billing.domain.InvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, UUID> {

	List<InvoiceLine> findAllByInvoiceIdOrderByCreatedAtAsc(UUID invoiceId);

	List<InvoiceLine> findAllByInvoiceIdIn(Collection<UUID> invoiceIds);

	Optional<InvoiceLine> findByIdAndInvoiceId(UUID id, UUID invoiceId);

	boolean existsByInvoiceIdAndChargeType(UUID invoiceId, ChargeType chargeType);
}
