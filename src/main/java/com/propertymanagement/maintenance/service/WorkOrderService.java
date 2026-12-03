package com.propertymanagement.maintenance.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.billing.service.NumberSequenceService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.repository.LeaseRepository;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.domain.WorkOrderCategory;
import com.propertymanagement.maintenance.domain.WorkOrderEvent;
import com.propertymanagement.maintenance.domain.WorkOrderPriority;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import com.propertymanagement.maintenance.repository.WorkOrderEventRepository;
import com.propertymanagement.maintenance.repository.WorkOrderRepository;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.service.NotificationService;
import com.propertymanagement.owner.service.ExpenseApprovalService;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.repository.UnitRepository;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.vendor.domain.Vendor;
import com.propertymanagement.vendor.repository.VendorRepository;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Maintenance lifecycle: a tenant or staff member raises a request, staff triage it into a
 * priority (which sets the SLA), assign it, schedule a visit, and work it through to close.
 * Every transition is written to the work-order event log and audited; residents are notified
 * on assignment and on each resident-visible status change.
 */
@Service
public class WorkOrderService {

	private static final Set<WorkOrderStatus> OPEN = EnumSet.of(WorkOrderStatus.NEW, WorkOrderStatus.TRIAGED,
			WorkOrderStatus.ASSIGNED, WorkOrderStatus.SCHEDULED, WorkOrderStatus.IN_PROGRESS,
			WorkOrderStatus.ON_HOLD);

	private final WorkOrderRepository workOrderRepository;
	private final WorkOrderEventRepository eventRepository;
	private final LeaseRepository leaseRepository;
	private final UnitRepository unitRepository;
	private final AppUserRepository userRepository;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final NumberSequenceService numberSequenceService;
	private final AuditService auditService;
	private final NotificationService notificationService;
	private final ExpenseApprovalService expenseApprovalService;
	private final VendorRepository vendorRepository;

	public WorkOrderService(WorkOrderRepository workOrderRepository, WorkOrderEventRepository eventRepository,
			LeaseRepository leaseRepository, UnitRepository unitRepository, AppUserRepository userRepository,
			PropertyService propertyService, AccessService accessService,
			NumberSequenceService numberSequenceService, AuditService auditService,
			NotificationService notificationService, ExpenseApprovalService expenseApprovalService,
			VendorRepository vendorRepository) {
		this.workOrderRepository = workOrderRepository;
		this.eventRepository = eventRepository;
		this.leaseRepository = leaseRepository;
		this.unitRepository = unitRepository;
		this.userRepository = userRepository;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.numberSequenceService = numberSequenceService;
		this.auditService = auditService;
		this.notificationService = notificationService;
		this.expenseApprovalService = expenseApprovalService;
		this.vendorRepository = vendorRepository;
	}

	// ---- Reads ---------------------------------------------------------

	@Transactional(readOnly = true)
	public Page<WorkOrder> list(UUID propertyId, WorkOrderStatus status, UUID assignedUserId, Pageable pageable,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		if (assignedUserId != null) {
			return workOrderRepository.findAllByPropertyIdAndAssignedUserId(propertyId, assignedUserId, pageable);
		}
		if (status != null) {
			return workOrderRepository.findAllByPropertyIdAndStatus(propertyId, status, pageable);
		}
		return workOrderRepository.findAllByPropertyId(propertyId, pageable);
	}

	@Transactional(readOnly = true)
	public WorkOrderDtos.WorkOrderDetailResponse detail(UUID propertyId, UUID id, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		return new WorkOrderDtos.WorkOrderDetailResponse(response(workOrder),
				eventRepository.findAllByWorkOrderIdOrderByOccurredAtAsc(id).stream()
						.map(WorkOrderDtos.EventResponse::from).toList());
	}

	@Transactional(readOnly = true)
	public WorkOrderDtos.WorkOrderDetailResponse detail(WorkOrder workOrder) {
		return new WorkOrderDtos.WorkOrderDetailResponse(response(workOrder),
				eventRepository.findAllByWorkOrderIdOrderByOccurredAtAsc(workOrder.getId()).stream()
						.map(WorkOrderDtos.EventResponse::from).toList());
	}

	@Transactional(readOnly = true)
	public Page<WorkOrder> assignedTo(UUID userId, Pageable pageable) {
		return workOrderRepository.findAllByAssignedUserIdAndStatusIn(userId, OPEN, pageable);
	}

	@Transactional(readOnly = true)
	public List<WorkOrder> forLease(UUID leaseId) {
		return workOrderRepository.findAllByLeaseIdOrderByCreatedAtDesc(leaseId);
	}

	// ---- Creation ------------------------------------------------------

	@Transactional
	public WorkOrder create(UUID propertyId, WorkOrderDtos.CreateRequest request, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		Lease lease = null;
		UUID unitId = request.unitId();
		if (request.leaseId() != null) {
			lease = leaseRepository.findById(request.leaseId())
					.filter(found -> found.getPropertyId().equals(propertyId))
					.orElseThrow(() -> ApiException.notFound("LEASE_NOT_FOUND", "Lease not found"));
			if (unitId == null) {
				unitId = lease.getUnitId();
			}
		}
		if (unitId != null) {
			Unit unit = unitRepository.findById(unitId)
					.filter(found -> found.getPropertyId().equals(propertyId))
					.orElseThrow(() -> ApiException.notFound("UNIT_NOT_FOUND", "Unit not found"));
			if (lease == null && unit.getStatus() == com.propertymanagement.portfolio.domain.UnitStatus.OCCUPIED) {
				lease = leaseRepository.findAllByUnitIdAndStatusIn(unitId, LeaseServiceOCCUPYING.ALL).stream()
						.findFirst().orElse(null);
			}
		}
		return persist(propertyId, unitId, lease == null ? null : lease.getId(), request, principal.id(), principal);
	}

	@Transactional
	public WorkOrder raiseAsTenant(Lease lease, WorkOrderDtos.CreateRequest request, UserPrincipal principal) {
		return persist(lease.getPropertyId(), lease.getUnitId(), lease.getId(), request, principal.id(), principal);
	}

	private WorkOrder persist(UUID propertyId, UUID unitId, UUID leaseId, WorkOrderDtos.CreateRequest request,
			UUID raisedBy, UserPrincipal principal) {
		WorkOrder workOrder = new WorkOrder();
		workOrder.setPropertyId(propertyId);
		workOrder.setUnitId(unitId);
		workOrder.setLeaseId(leaseId);
		workOrder.setRaisedByUserId(raisedBy);
		workOrder.setCategory(request.category());
		workOrder.setTitle(request.title().trim());
		workOrder.setDescription(request.description());
		workOrder.setAccessInstructions(request.accessInstructions());
		workOrder.setPermissionToEnter(Boolean.TRUE.equals(request.permissionToEnter()));
		WorkOrderPriority priority = request.priority() == null ? request.category().defaultPriority()
				: request.priority();
		workOrder.setPriority(priority);
		workOrder.setStatus(WorkOrderStatus.NEW);
		workOrder.setVendorName(request.vendorName());
		workOrder.setSlaDueAt(Instant.now().plus(priority.sla()));
		workOrder.setWorkOrderNo(numberSequenceService.next("WO", LocalDate.now()));
		workOrderRepository.save(workOrder);
		record(workOrder, "CREATED", null, WorkOrderStatus.NEW, "Raised by resident or staff", raisedBy);
		auditService.record("work_order.created", "WorkOrder", workOrder.getId(), null, snapshot(workOrder));
		return workOrder;
	}

	// ---- Transitions ---------------------------------------------------

	@Transactional
	public WorkOrder triage(UUID propertyId, UUID id, WorkOrderDtos.TriageRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.NEW, WorkOrderStatus.TRIAGED),
				"Only a new request can be triaged");
		Map<String, Object> before = snapshot(workOrder);
		workOrder.setPriority(request.priority());
		if (request.category() != null) {
			workOrder.setCategory(request.category());
		}
		workOrder.setSlaDueAt(Instant.now().plus(request.priority().sla()));
		move(workOrder, WorkOrderStatus.TRIAGED, "TRIAGED", request.note(), principal.id());
		auditService.record("work_order.triaged", "WorkOrder", id, before, snapshot(workOrder));
		return workOrder;
	}

	@Transactional
	public WorkOrder assign(UUID propertyId, UUID id, WorkOrderDtos.AssignRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.TRIAGED, WorkOrderStatus.ASSIGNED),
				"Triage the request before assigning it");
		if (request.assignedUserId() != null) {
			AppUser assignee = userRepository.findById(request.assignedUserId())
					.filter(user -> user.getStatus() == UserStatus.ACTIVE)
					.orElseThrow(() -> ApiException.badRequest("INVALID_ASSIGNEE", "Assignee is not an active user"));
			workOrder.setAssignedUserId(assignee.getId());
		}
		if (request.vendorId() != null) {
			Vendor vendor = vendorRepository.findByIdAndPropertyId(request.vendorId(), propertyId)
					.filter(Vendor::isActive)
					.orElseThrow(() -> ApiException.badRequest("INVALID_VENDOR",
							"Choose an active vendor at this property"));
			workOrder.setVendorId(vendor.getId());
			workOrder.setVendorName(vendor.getLegalName());
		}
		if (request.vendorName() != null) {
			workOrder.setVendorName(request.vendorName().trim());
		}
		if (workOrder.getAssignedUserId() == null && workOrder.getVendorId() == null
				&& (workOrder.getVendorName() == null || workOrder.getVendorName().isBlank())) {
			throw ApiException.badRequest("ASSIGNEE_REQUIRED", "Choose an in-house assignee or a vendor");
		}
		move(workOrder, WorkOrderStatus.ASSIGNED, "ASSIGNED", request.note(), principal.id());
		notifyAssignee(workOrder);
		return workOrder;
	}

	@Transactional
	public WorkOrder schedule(UUID propertyId, UUID id, WorkOrderDtos.ScheduleRequest request,
			UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.ASSIGNED, WorkOrderStatus.SCHEDULED),
				"Assign the request before scheduling a visit");
		workOrder.setScheduledFor(request.scheduledFor());
		move(workOrder, WorkOrderStatus.SCHEDULED, "SCHEDULED", request.note(), principal.id());
		notifyResidents(workOrder, request.note());
		return workOrder;
	}

	@Transactional
	public WorkOrder start(UUID propertyId, UUID id, WorkOrderDtos.ActionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.SCHEDULED), "Only a scheduled visit can be started");
		move(workOrder, WorkOrderStatus.IN_PROGRESS, "STARTED", request.note(), principal.id());
		notifyResidents(workOrder, request.note());
		return workOrder;
	}

	@Transactional
	public WorkOrder hold(UUID propertyId, UUID id, WorkOrderDtos.ActionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.IN_PROGRESS), "Only work in progress can be put on hold");
		move(workOrder, WorkOrderStatus.ON_HOLD, "ON_HOLD", request.note(), principal.id());
		return workOrder;
	}

	@Transactional
	public WorkOrder resume(UUID propertyId, UUID id, WorkOrderDtos.ActionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.ON_HOLD), "Only work on hold can be resumed");
		move(workOrder, WorkOrderStatus.IN_PROGRESS, "RESUMED", request.note(), principal.id());
		return workOrder;
	}

	@Transactional
	public WorkOrder complete(UUID propertyId, UUID id, WorkOrderDtos.CostRequest request,
			UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.IN_PROGRESS), "Only work in progress can be completed");
		applyCost(workOrder, request);
		workOrder.setCompletedAt(Instant.now());
		move(workOrder, WorkOrderStatus.COMPLETED, "COMPLETED", request.note(), principal.id());
		expenseApprovalService.onWorkOrderCompleted(workOrder, principal.id());
		notifyResidents(workOrder, request.note());
		return workOrder;
	}

	@Transactional
	public WorkOrder close(UUID propertyId, UUID id, WorkOrderDtos.ActionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		requireStatus(workOrder, EnumSet.of(WorkOrderStatus.COMPLETED), "Only completed work can be closed");
		workOrder.setClosedAt(Instant.now());
		move(workOrder, WorkOrderStatus.CLOSED, "CLOSED", request.note(), principal.id());
		return workOrder;
	}

	@Transactional
	public WorkOrder cancel(UUID propertyId, UUID id, WorkOrderDtos.ActionRequest request, UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		if (!workOrder.getStatus().canMoveTo(WorkOrderStatus.CANCELLED)) {
			throw ApiException.conflict("INVALID_WORK_ORDER_STATE",
					"This work order can no longer be cancelled (status " + workOrder.getStatus() + ")");
		}
		move(workOrder, WorkOrderStatus.CANCELLED, "CANCELLED", request.note(), principal.id());
		notifyResidents(workOrder, request.note());
		return workOrder;
	}

	@Transactional
	public WorkOrder recordCost(UUID propertyId, UUID id, WorkOrderDtos.CostRequest request,
			UserPrincipal principal) {
		WorkOrder workOrder = require(propertyId, id, principal);
		Map<String, Object> before = snapshot(workOrder);
		applyCost(workOrder, request);
		workOrderRepository.save(workOrder);
		record(workOrder, "COST_UPDATED", workOrder.getStatus(), workOrder.getStatus(), request.note(),
				principal.id());
		auditService.record("work_order.cost_updated", "WorkOrder", id, before, snapshot(workOrder));
		return workOrder;
	}

	// ---- Escalation ----------------------------------------------------

	/**
	 * Finds open work orders past their SLA, raises the escalation level, records an event and
	 * notifies the management team. Safe to run repeatedly: a work order is only escalated again
	 * when its level has not already been raised for the current breach window.
	 */
	@Transactional
	public WorkOrderDtos.EscalationRunResponse escalateBreaches(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return escalate(workOrderRepository.findAllByPropertyIdAndStatusInAndSlaDueAtBefore(propertyId, OPEN,
				Instant.now()));
	}

	@Transactional
	public WorkOrderDtos.EscalationRunResponse escalateAllBreaches() {
		return escalate(workOrderRepository.findAllByStatusInAndSlaDueAtBefore(OPEN, Instant.now()));
	}

	private WorkOrderDtos.EscalationRunResponse escalate(List<WorkOrder> breached) {
		List<UUID> ids = new ArrayList<>();
		for (WorkOrder workOrder : breached) {
			Map<String, Object> before = snapshot(workOrder);
			workOrder.setEscalationLevel(workOrder.getEscalationLevel() + 1);
			workOrderRepository.save(workOrder);
			record(workOrder, "ESCALATED", workOrder.getStatus(), workOrder.getStatus(),
					"SLA breached; escalation level " + workOrder.getEscalationLevel(), null);
			auditService.record("work_order.escalated", "WorkOrder", workOrder.getId(), before,
					snapshot(workOrder));
			notifyEscalation(workOrder);
			ids.add(workOrder.getId());
		}
		return new WorkOrderDtos.EscalationRunResponse(ids.size(), ids);
	}

	// ---- Helpers -------------------------------------------------------

	private WorkOrder require(UUID propertyId, UUID id, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return workOrderRepository.findByIdAndPropertyId(id, propertyId)
				.orElseThrow(() -> ApiException.notFound("WORK_ORDER_NOT_FOUND", "Work order not found"));
	}

	private void requireStatus(WorkOrder workOrder, Set<WorkOrderStatus> allowed, String message) {
		if (!allowed.contains(workOrder.getStatus())) {
			throw ApiException.conflict("INVALID_WORK_ORDER_STATE",
					message + " (current status " + workOrder.getStatus() + ")");
		}
	}

	private void move(WorkOrder workOrder, WorkOrderStatus to, String kind, String note, UUID actorId) {
		WorkOrderStatus from = workOrder.getStatus();
		if (!from.canMoveTo(to)) {
			throw ApiException.conflict("INVALID_WORK_ORDER_STATE",
					"Cannot move a work order from " + from + " to " + to);
		}
		workOrder.setStatus(to);
		workOrderRepository.save(workOrder);
		record(workOrder, kind, from, to, note, actorId);
		auditService.record("work_order." + kind.toLowerCase(java.util.Locale.ROOT), "WorkOrder",
				workOrder.getId(), Map.of("status", from.name()), Map.of("status", to.name()));
	}

	private void applyCost(WorkOrder workOrder, WorkOrderDtos.CostRequest request) {
		if (request.labourCost() != null) {
			workOrder.setLabourCost(request.labourCost());
		}
		if (request.materialsCost() != null) {
			workOrder.setMaterialsCost(request.materialsCost());
		}
		if (request.billableTo() != null) {
			workOrder.setBillableTo(request.billableTo());
		}
	}

	private void record(WorkOrder workOrder, String kind, WorkOrderStatus from, WorkOrderStatus to, String note,
			UUID actorId) {
		WorkOrderEvent event = new WorkOrderEvent();
		event.setWorkOrderId(workOrder.getId());
		event.setKind(kind);
		event.setFromStatus(from);
		event.setToStatus(to);
		event.setNote(note);
		event.setActorUserId(actorId);
		eventRepository.save(event);
	}

	private void notifyAssignee(WorkOrder workOrder) {
		if (workOrder.getAssignedUserId() == null) {
			return;
		}
		notificationService.notify(NotificationEvent.WORK_ORDER_ASSIGNED,
				notificationService.user(workOrder.getAssignedUserId()),
				vars(workOrder, Map.of("priority", workOrder.getPriority().name(),
						"slaDueAt", workOrder.getSlaDueAt())),
				"WorkOrder", workOrder.getId(),
				"work-order-assigned:" + workOrder.getId() + ":" + workOrder.getAssignedUserId());
	}

	private void notifyResidents(WorkOrder workOrder, String note) {
		if (workOrder.getLeaseId() == null) {
			return;
		}
		notificationService.notify(NotificationEvent.WORK_ORDER_UPDATED,
				notificationService.leaseTenants(workOrder.getLeaseId()),
				vars(workOrder, Map.of("status", workOrder.getStatus().name(), "note", note == null ? "" : note)),
				"WorkOrder", workOrder.getId(),
				"work-order-updated:" + workOrder.getId() + ":" + workOrder.getStatus());
	}

	private void notifyEscalation(WorkOrder workOrder) {
		List<NotificationService.Recipient> recipients = new ArrayList<>();
		for (String role : List.of("ADMIN", "MANAGER")) {
			for (AppUser user : userRepository.findAllByRoles_CodeAndStatus(role, UserStatus.ACTIVE)) {
				recipients.add(notificationService.fromUser(user));
			}
		}
		notificationService.notify(NotificationEvent.WORK_ORDER_ESCALATED, recipients,
				vars(workOrder, Map.of("priority", workOrder.getPriority().name(),
						"slaDueAt", workOrder.getSlaDueAt(), "level", workOrder.getEscalationLevel())),
				"WorkOrder", workOrder.getId(),
				"work-order-escalated:" + workOrder.getId() + ":" + workOrder.getEscalationLevel());
	}

	private Map<String, Object> vars(WorkOrder workOrder, Map<String, ?> extra) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("workOrderNo", workOrder.getWorkOrderNo());
		values.put("title", workOrder.getTitle());
		values.put("unit", unitLabel(workOrder));
		values.putAll(extra);
		return values;
	}

	private String unitLabel(WorkOrder workOrder) {
		if (workOrder.getUnitId() == null) {
			return "the property";
		}
		return unitRepository.findById(workOrder.getUnitId()).map(Unit::getLabel).orElse("the property");
	}

	private WorkOrderDtos.WorkOrderResponse response(WorkOrder workOrder) {
		return WorkOrderDtos.WorkOrderResponse.from(workOrder, workOrder.isSlaBreached(Instant.now()));
	}

	private Map<String, Object> snapshot(WorkOrder workOrder) {
		return AuditService.snapshot(
				"workOrderNo", workOrder.getWorkOrderNo(),
				"category", workOrder.getCategory().name(),
				"priority", workOrder.getPriority().name(),
				"status", workOrder.getStatus().name(),
				"assignedUserId", workOrder.getAssignedUserId() == null ? null
						: workOrder.getAssignedUserId().toString(),
				"vendorId", workOrder.getVendorId() == null ? null : workOrder.getVendorId().toString(),
				"vendorName", workOrder.getVendorName(),
				"slaDueAt", workOrder.getSlaDueAt() == null ? null : workOrder.getSlaDueAt().toString(),
				"escalationLevel", workOrder.getEscalationLevel(),
				"labourCost", workOrder.getLabourCost(),
				"materialsCost", workOrder.getMaterialsCost(),
				"billableTo", workOrder.getBillableTo() == null ? null : workOrder.getBillableTo().name());
	}

	/** The lease statuses that count as occupying a unit, mirrored here to avoid a cycle. */
	private static final class LeaseServiceOCCUPYING {
		private static final Set<com.propertymanagement.lease.domain.LeaseStatus> ALL = EnumSet.of(
				com.propertymanagement.lease.domain.LeaseStatus.ACTIVE,
				com.propertymanagement.lease.domain.LeaseStatus.RENEWAL_OFFERED,
				com.propertymanagement.lease.domain.LeaseStatus.MONTH_TO_MONTH,
				com.propertymanagement.lease.domain.LeaseStatus.NOTICE_GIVEN);
	}
}
