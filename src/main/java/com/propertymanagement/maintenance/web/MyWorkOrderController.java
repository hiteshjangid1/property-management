package com.propertymanagement.maintenance.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.maintenance.service.WorkOrderService;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** The technician's mobile task list: open work orders assigned to the signed-in user. */
@RestController
@RequestMapping("/api/v1/me/work-orders")
public class MyWorkOrderController {

	private final WorkOrderService workOrderService;

	public MyWorkOrderController(WorkOrderService workOrderService) {
		this.workOrderService = workOrderService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public PageResponse<WorkOrderDtos.WorkOrderResponse> list(
			@PageableDefault(size = 50, sort = "slaDueAt") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(workOrderService.assignedTo(principal.id(), pageable),
				workOrder -> WorkOrderDtos.WorkOrderResponse.from(workOrder,
						workOrder.isSlaBreached(Instant.now())));
	}
}
