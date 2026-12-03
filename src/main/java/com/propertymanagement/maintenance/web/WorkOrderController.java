package com.propertymanagement.maintenance.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.maintenance.domain.WorkOrderStatus;
import com.propertymanagement.maintenance.service.WorkOrderService;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/work-orders")
public class WorkOrderController {

	private final WorkOrderService workOrderService;

	public WorkOrderController(WorkOrderService workOrderService) {
		this.workOrderService = workOrderService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public PageResponse<WorkOrderDtos.WorkOrderResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) WorkOrderStatus status,
			@RequestParam(required = false) UUID assignedUserId,
			@PageableDefault(size = 50, sort = "createdAt") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(workOrderService.list(propertyId, status, assignedUserId, pageable, principal),
				workOrder -> WorkOrderDtos.WorkOrderResponse.from(workOrder,
						workOrder.isSlaBreached(java.time.Instant.now())));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody WorkOrderDtos.CreateRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.create(propertyId, request, principal));
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('workorder:read')")
	public WorkOrderDtos.WorkOrderDetailResponse detail(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(propertyId, id, principal);
	}

	@PostMapping("/{id}/triage")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse triage(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody WorkOrderDtos.TriageRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.triage(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/assign")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse assign(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody WorkOrderDtos.AssignRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.assign(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/schedule")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse schedule(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody WorkOrderDtos.ScheduleRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.schedule(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/start")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse start(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.start(propertyId, id, note(request), principal));
	}

	@PostMapping("/{id}/hold")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse hold(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.hold(propertyId, id, note(request), principal));
	}

	@PostMapping("/{id}/resume")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse resume(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.resume(propertyId, id, note(request), principal));
	}

	@PostMapping("/{id}/complete")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse complete(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody WorkOrderDtos.CostRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.complete(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/close")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse close(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.close(propertyId, id, note(request), principal));
	}

	@PostMapping("/{id}/cancel")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse cancel(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody(required = false) WorkOrderDtos.ActionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.cancel(propertyId, id, note(request), principal));
	}

	@PostMapping("/{id}/cost")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.WorkOrderDetailResponse cost(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody WorkOrderDtos.CostRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.detail(workOrderService.recordCost(propertyId, id, request, principal));
	}

	@PostMapping("/escalations/run")
	@PreAuthorize("hasAuthority('workorder:write')")
	public WorkOrderDtos.EscalationRunResponse escalate(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return workOrderService.escalateBreaches(propertyId, principal);
	}

	private static WorkOrderDtos.ActionRequest note(WorkOrderDtos.ActionRequest request) {
		return request == null ? new WorkOrderDtos.ActionRequest(null) : request;
	}
}
