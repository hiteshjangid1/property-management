package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.LeaseAmendment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LeaseAmendmentRepository extends JpaRepository<LeaseAmendment, UUID> {

	List<LeaseAmendment> findAllByLeaseIdOrderByEffectiveOnAscCreatedAtAsc(UUID leaseId);
}
