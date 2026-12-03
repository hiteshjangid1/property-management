package com.propertymanagement.maintenance.web.dto;

import com.propertymanagement.maintenance.domain.BillableTo;
import com.propertymanagement.maintenance.domain.WorkOrder;
import com.propertymanagement.maintenance.domain.WorkOrderCategory;
import com.propertymanagement.maintenance.domain.WorkOrderEvent;
import com.propertymanagement.maintenance.domain.WorkOrderPriority;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WorkOrderDtos {

	private WorkOrderDtos() {
	}

	public record CreateRequest(
			UUID unitId,
			UUID leaseId,
			@NotNull WorkOrderCategory category,
			@NotBlank @Size(max = 200) String title,
			@Size(max = 4000) String description,
			@Size(max = 1000) String accessInstructions,
			Boolean permissionToEnter,
			WorkOrderPriority priority,
			@Size(max = 255) String vendorName) {
	}

	public record TriageRequest(@NotNull WorkOrderPriority priority, WorkOrderCategory category,
			@Size(max = 2000) String note) {
	}

	public record AssignRequest(UUID assignedUserId, UUID vendorId, @Size(max = 255) String vendorName,
			@Size(max = 2000) String note) {
	}

	public record ScheduleRequest(@NotNull Instant scheduledFor, @Size(max = 2000) String note) {
	}

	public record ActionRequest(@Size(max = 2000) String note) {
	}

	public record CostRequest(
			@DecimalMin("0") BigDecimal labourCost,
			@DecimalMin("0") BigDecimal materialsCost,
			BillableTo billableTo,
			@Size(max = 2000) String note) {
	}

	public record WorkOrderResponse(UUID id, UUID propertyId, UUID unitId, UUID leaseId, String workOrderNo,
			UUID raisedByUserId, WorkOrderCategory category, String title, String description,
			String accessInstructions, boolean permissionToEnter, WorkOrderPriority priority,
			WorkOrderStatus status, Instant slaDueAt, boolean slaBreached, UUID assignedUserId, UUID vendorId,
			String vendorName, Instant scheduledFor, BigDecimal labourCost, BigDecimal materialsCost,
			BillableTo billableTo, int escalationLevel, Instant completedAt, Instant closedAt,
			Instant createdAt, Instant updatedAt) {

		public static WorkOrderResponse from(WorkOrder workOrder, boolean slaBreached) {
			return new WorkOrderResponse(workOrder.getId(), workOrder.getPropertyId(), workOrder.getUnitId(),
					workOrder.getLeaseId(), workOrder.getWorkOrderNo(), workOrder.getRaisedByUserId(),
					workOrder.getCategory(), workOrder.getTitle(), workOrder.getDescription(),
					workOrder.getAccessInstructions(), workOrder.isPermissionToEnter(), workOrder.getPriority(),
					workOrder.getStatus(), workOrder.getSlaDueAt(), slaBreached, workOrder.getAssignedUserId(),
					workOrder.getVendorId(), workOrder.getVendorName(), workOrder.getScheduledFor(),
					workOrder.getLabourCost(), workOrder.getMaterialsCost(), workOrder.getBillableTo(),
					workOrder.getEscalationLevel(), workOrder.getCompletedAt(), workOrder.getClosedAt(),
					workOrder.getCreatedAt(), workOrder.getUpdatedAt());
		}
	}

	public record EventResponse(UUID id, String kind, WorkOrderStatus fromStatus, WorkOrderStatus toStatus,
			String note, UUID actorUserId, Instant occurredAt) {

		public static EventResponse from(WorkOrderEvent event) {
			return new EventResponse(event.getId(), event.getKind(), event.getFromStatus(), event.getToStatus(),
					event.getNote(), event.getActorUserId(), event.getOccurredAt());
		}
	}

	public record WorkOrderDetailResponse(WorkOrderResponse workOrder, List<EventResponse> events) {
	}

	public record EscalationRunResponse(int escalated, List<UUID> workOrderIds) {
	}
}
