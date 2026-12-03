package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.QuoteStatus;
import com.propertymanagement.vendor.domain.VendorQuote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VendorQuoteRepository extends JpaRepository<VendorQuote, UUID> {

	List<VendorQuote> findAllByWorkOrderIdOrderByCreatedAtDesc(UUID workOrderId);

	List<VendorQuote> findAllByVendorIdOrderByCreatedAtDesc(UUID vendorId);

	List<VendorQuote> findAllByWorkOrderIdAndStatusIn(UUID workOrderId, Collection<QuoteStatus> statuses);

	Optional<VendorQuote> findByIdAndVendorId(UUID id, UUID vendorId);

	Optional<VendorQuote> findFirstByWorkOrderIdAndVendorIdOrderByCreatedAtDesc(UUID workOrderId, UUID vendorId);

	boolean existsByWorkOrderIdAndVendorIdAndStatusIn(UUID workOrderId, UUID vendorId,
			Collection<QuoteStatus> statuses);
}
