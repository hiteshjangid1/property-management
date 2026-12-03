package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.VendorInvoice;
import com.propertymanagement.vendor.domain.VendorInvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VendorInvoiceRepository extends JpaRepository<VendorInvoice, UUID> {

	List<VendorInvoice> findAllByPropertyIdOrderByInvoiceDateDesc(UUID propertyId);

	List<VendorInvoice> findAllByVendorIdOrderByInvoiceDateDesc(UUID vendorId);

	List<VendorInvoice> findAllByPropertyIdAndStatusInOrderByDueOnAsc(UUID propertyId,
			Collection<VendorInvoiceStatus> statuses);

	List<VendorInvoice> findAllByVendorIdAndStatusInOrderByDueOnAsc(UUID vendorId,
			Collection<VendorInvoiceStatus> statuses);

	Optional<VendorInvoice> findByIdAndVendorId(UUID id, UUID vendorId);

	Optional<VendorInvoice> findByIdAndPropertyId(UUID id, UUID propertyId);

	boolean existsByVendorIdAndInvoiceNoIgnoreCase(UUID vendorId, String invoiceNo);
}
