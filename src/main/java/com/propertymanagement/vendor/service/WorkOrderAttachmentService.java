package com.propertymanagement.vendor.service;

import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.repository.DocumentRepository;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.WorkOrderAttachment;
import com.propertymanagement.vendor.repository.WorkOrderAttachmentRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Photo attachments on work orders and the unit-level maintenance history. */
@Service
public class WorkOrderAttachmentService {

	private final WorkOrderAttachmentRepository attachmentRepository;
	private final WorkOrderRepository workOrderRepository;
	private final DocumentRepository documentRepository;
	private final DocumentService documentService;
	private final UnitRepository unitRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;

	public WorkOrderAttachmentService(WorkOrderAttachmentRepository attachmentRepository,
			WorkOrderRepository workOrderRepository, DocumentRepository documentRepository,
			DocumentService documentService, UnitRepository unitRepository, PropertyService propertyService,
			AccessService accessService) {
		this.attachmentRepository = attachmentRepository;
		this.workOrderRepository = workOrderRepository;
		this.documentRepository = documentRepository;
		this.documentService = documentService;
		this.unitRepository = unitRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
	}

	@Transactional(readOnly = true)
	public List<VendorDtos.AttachmentResponse> list(UUID propertyId, UUID workOrderId,
			UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		return attachmentRepository.findAllByWorkOrderIdOrderByCreatedAtAsc(workOrderId).stream()
				.map(attachment -> response(attachment))
				.filter(java.util.Objects::nonNull)
				.toList();
	}

	@Transactional
	public VendorDtos.AttachmentResponse upload(UUID propertyId, UUID workOrderId, MultipartFile file,
			UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		Document document = documentService.uploadFor(Document.OWNER_WORK_ORDER, workOrderId,
				"work-orders/" + workOrderId, "MAINTENANCE_PHOTO", file, principal.id());
		WorkOrderAttachment attachment = new WorkOrderAttachment();
		attachment.setWorkOrderId(workOrderId);
		attachment.setDocumentId(document.getId());
		attachmentRepository.save(attachment);
		return new VendorDtos.AttachmentResponse(attachment.getId(), document.getId(),
				document.getFileName(), document.getMimeType(), document.getSizeBytes(),
				attachment.getCreatedAt());
	}

	@Transactional(readOnly = true)
	public DocumentService.DocumentDownload download(UUID propertyId, UUID workOrderId, UUID documentId,
			UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		if (!attachmentRepository.existsByWorkOrderIdAndDocumentId(workOrderId, documentId)) {
			throw ApiException.notFound("ATTACHMENT_NOT_FOUND", "Attachment not found");
		}
		return documentService.downloadFor(Document.OWNER_WORK_ORDER, workOrderId, documentId);
	}

	@Transactional
	public void delete(UUID propertyId, UUID workOrderId, UUID documentId, UserPrincipal principal) {
		requireWorkOrder(propertyId, workOrderId, principal);
		WorkOrderAttachment attachment = attachmentRepository
				.findAllByWorkOrderIdOrderByCreatedAtAsc(workOrderId).stream()
				.filter(found -> found.getDocumentId().equals(documentId))
				.findFirst()
				.orElseThrow(() -> ApiException.notFound("ATTACHMENT_NOT_FOUND", "Attachment not found"));
		attachmentRepository.delete(attachment);
		documentService.deleteFor(Document.OWNER_WORK_ORDER, workOrderId, documentId);
	}

	@Transactional(readOnly = true)
	public VendorDtos.UnitHistoryResponse unitHistory(UUID propertyId, UUID unitId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Unit unit = unitRepository.findById(unitId)
				.filter(found -> found.getPropertyId().equals(propertyId))
				.orElseThrow(() -> ApiException.notFound("UNIT_NOT_FOUND", "Unit not found"));
		List<WorkOrder> workOrders = workOrderRepository.findAllByUnitIdOrderByCreatedAtDesc(unit.getId());
		BigDecimal total = workOrders.stream()
				.map(this::cost)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		return new VendorDtos.UnitHistoryResponse(unit.getId(),
				workOrders.stream().map(WorkOrder::getId).toList(), total);
	}

	private BigDecimal cost(WorkOrder workOrder) {
		BigDecimal labour = workOrder.getLabourCost() == null ? BigDecimal.ZERO : workOrder.getLabourCost();
		BigDecimal materials = workOrder.getMaterialsCost() == null
				? BigDecimal.ZERO : workOrder.getMaterialsCost();
		return labour.add(materials);
	}

	private VendorDtos.AttachmentResponse response(WorkOrderAttachment attachment) {
		return documentRepository.findById(attachment.getDocumentId())
				.map(document -> new VendorDtos.AttachmentResponse(attachment.getId(), document.getId(),
						document.getFileName(), document.getMimeType(), document.getSizeBytes(),
						attachment.getCreatedAt()))
				.orElse(null);
	}

	private WorkOrder requireWorkOrder(UUID propertyId, UUID workOrderId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return workOrderRepository.findByIdAndPropertyId(workOrderId, propertyId)
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
	}
}
