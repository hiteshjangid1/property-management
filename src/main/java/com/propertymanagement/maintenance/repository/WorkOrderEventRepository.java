package com.propertymanagement.maintenance.repository;

import com.propertymanagement.maintenance.domain.WorkOrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderEventRepository extends JpaRepository<WorkOrderEvent, UUID> {

	List<WorkOrderEvent> findAllByWorkOrderIdOrderByOccurredAtAsc(UUID workOrderId);
}
