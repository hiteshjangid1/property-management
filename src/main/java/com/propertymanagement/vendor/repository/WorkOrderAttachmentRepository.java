package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.WorkOrderAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderAttachmentRepository extends JpaRepository<WorkOrderAttachment, UUID> {

	List<WorkOrderAttachment> findAllByWorkOrderIdOrderByCreatedAtAsc(UUID workOrderId);

	boolean existsByWorkOrderIdAndDocumentId(UUID workOrderId, UUID documentId);
}
