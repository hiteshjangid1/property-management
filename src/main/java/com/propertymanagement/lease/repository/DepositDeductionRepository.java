package com.propertymanagement.lease.repository;

import com.propertymanagement.lease.domain.DepositDeduction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DepositDeductionRepository extends JpaRepository<DepositDeduction, UUID> {

	List<DepositDeduction> findAllByDepositIdOrderByCreatedAtAsc(UUID depositId);
}
