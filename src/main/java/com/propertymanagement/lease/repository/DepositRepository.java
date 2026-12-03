package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.Deposit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepositRepository extends JpaRepository<Deposit, UUID> {

	Optional<Deposit> findByLeaseId(UUID leaseId);

	List<Deposit> findAllByLeaseIdIn(List<UUID> leaseIds);
}
