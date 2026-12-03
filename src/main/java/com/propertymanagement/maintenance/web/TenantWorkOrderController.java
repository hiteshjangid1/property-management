package com.propertymanagement.maintenance.web;

import com.propertymanagement.lease.domain.Lease;
import com.propertymanagement.lease.service.TenantPortalService;
import com.propertymanagement.maintenance.service.WorkOrderService;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tenant self-service maintenance requests; portal access to the lease is re-checked on every call. */
@RestController
@RequestMapping("/api/v1/portal/leases/{leaseId}/work-orders")
public class TenantWorkOrderController {

	private final TenantPortalService tenantPortalService;
	private final WorkOrderService workOrderService;

	public TenantWorkOrderController(TenantPortalService tenantPortalService, WorkOrderService workOrderService) {
		this.tenantPortalService = tenantPortalService;
		this.workOrderService = workOrderService;
	}

	@GetMapping
	public List<WorkOrderDtos.WorkOrderResponse> list(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return workOrderService.forLease(leaseId).stream()
				.map(workOrder -> WorkOrderDtos.WorkOrderResponse.from(workOrder,
						workOrder.isSlaBreached(Instant.now())))
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public WorkOrderDtos.WorkOrderDetailResponse raise(@PathVariable UUID leaseId,
			@Valid @RequestBody WorkOrderDtos.CreateRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Lease lease = tenantPortalService.requireLease(principal.id(), leaseId);
		return workOrderService.detail(workOrderService.raiseAsTenant(lease, request, principal));
	}
}
