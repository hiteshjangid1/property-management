package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.RenewalOffer;
import com.propertymanagement.lease.domain.RenewalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RenewalOfferRepository extends JpaRepository<RenewalOffer, UUID> {

	List<RenewalOffer> findAllByLeaseIdOrderByCreatedAtDesc(UUID leaseId);

	Optional<RenewalOffer> findByIdAndLeaseId(UUID id, UUID leaseId);

	boolean existsByLeaseIdAndStatus(UUID leaseId, RenewalStatus status);

	List<RenewalOffer> findAllByLeaseIdAndStatus(UUID leaseId, RenewalStatus status);
}
