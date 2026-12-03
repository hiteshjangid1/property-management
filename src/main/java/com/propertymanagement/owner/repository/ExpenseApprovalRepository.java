package com.propertymanagement.owner.repository;

import com.propertymanagement.owner.domain.ExpenseApproval;
import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseApprovalRepository extends JpaRepository<ExpenseApproval, UUID> {

	List<ExpenseApproval> findAllByPropertyIdOrderByRequestedAtDesc(UUID propertyId);

	List<ExpenseApproval> findAllByPropertyIdAndStatusOrderByRequestedAtDesc(UUID propertyId,
			ExpenseApprovalStatus status);

	List<ExpenseApproval> findAllByPropertyIdInAndStatusOrderByRequestedAtDesc(Collection<UUID> propertyIds,
			ExpenseApprovalStatus status);

	List<ExpenseApproval> findAllByPropertyIdInOrderByRequestedAtDesc(Collection<UUID> propertyIds);

	Optional<ExpenseApproval> findByIdAndPropertyId(UUID id, UUID propertyId);

	Optional<ExpenseApproval> findByWorkOrderId(UUID workOrderId);

	boolean existsByWorkOrderId(UUID workOrderId);
}
