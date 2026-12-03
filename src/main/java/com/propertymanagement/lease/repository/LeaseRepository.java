package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.domain.LeaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaseRepository extends JpaRepository<Lease, UUID> {

	Page<Lease> findAllByPropertyId(UUID propertyId, Pageable pageable);

	Page<Lease> findAllByPropertyIdAndStatus(UUID propertyId, LeaseStatus status, Pageable pageable);

	Optional<Lease> findByIdAndPropertyId(UUID id, UUID propertyId);

	List<Lease> findAllByUnitIdAndStatusIn(UUID unitId, Collection<LeaseStatus> statuses);

	List<Lease> findAllByPropertyId(UUID propertyId);

	long countByUnitIdAndStatusIn(UUID unitId, Collection<LeaseStatus> statuses);
}
