package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.domain.VendorStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VendorRepository extends JpaRepository<Vendor, UUID> {

	List<Vendor> findAllByPropertyIdOrderByLegalNameAsc(UUID propertyId);

	List<Vendor> findAllByPropertyIdAndStatusOrderByLegalNameAsc(UUID propertyId, VendorStatus status);

	Optional<Vendor> findByIdAndPropertyId(UUID id, UUID propertyId);

	Optional<Vendor> findByUserId(UUID userId);

	boolean existsByPropertyIdAndEmailIgnoreCase(UUID propertyId, String email);
}
