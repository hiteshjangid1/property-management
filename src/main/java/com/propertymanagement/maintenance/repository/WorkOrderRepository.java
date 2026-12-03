package com.propertymanagement.maintenance.repository;

import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, UUID> {

	Page<WorkOrder> findAllByPropertyId(UUID propertyId, Pageable pageable);

	Page<WorkOrder> findAllByPropertyIdAndStatus(UUID propertyId, WorkOrderStatus status, Pageable pageable);

	Page<WorkOrder> findAllByPropertyIdAndAssignedUserId(UUID propertyId, UUID userId, Pageable pageable);

	Page<WorkOrder> findAllByAssignedUserIdAndStatusIn(UUID userId, Collection<WorkOrderStatus> statuses,
			Pageable pageable);

	Optional<WorkOrder> findByIdAndPropertyId(UUID id, UUID propertyId);

	List<WorkOrder> findAllByLeaseIdOrderByCreatedAtDesc(UUID leaseId);

	List<WorkOrder> findAllByUnitIdOrderByCreatedAtDesc(UUID unitId);

	List<WorkOrder> findAllByVendorIdOrderByCreatedAtDesc(UUID vendorId);

	Page<WorkOrder> findAllByVendorIdAndStatusIn(UUID vendorId, Collection<WorkOrderStatus> statuses,
			Pageable pageable);

	List<WorkOrder> findAllByStatusInAndSlaDueAtBefore(Collection<WorkOrderStatus> statuses, Instant before);

	List<WorkOrder> findAllByPropertyIdAndStatusInAndSlaDueAtBefore(UUID propertyId,
			Collection<WorkOrderStatus> statuses, Instant before);
}
