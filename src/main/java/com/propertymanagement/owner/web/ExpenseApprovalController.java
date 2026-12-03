package com.propertymanagement.owner.web;

import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import com.propertymanagement.owner.service.ExpenseApprovalService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/expense-approvals")
public class ExpenseApprovalController {

	private final ExpenseApprovalService approvalService;

	public ExpenseApprovalController(ExpenseApprovalService approvalService) {
		this.approvalService = approvalService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<OwnerPortalDtos.ExpenseApprovalResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) ExpenseApprovalStatus status,
			@AuthenticationPrincipal UserPrincipal principal) {
		return approvalService.list(propertyId, status, principal);
	}

	@PostMapping("/{id}/approve")
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.ExpenseApprovalResponse approve(@PathVariable UUID propertyId,
			@PathVariable UUID id, @Valid @RequestBody(required = false) OwnerPortalDtos.DecisionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return approvalService.approve(propertyId, id, request == null ? null : request.note(), principal);
	}

	@PostMapping("/{id}/reject")
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.ExpenseApprovalResponse reject(@PathVariable UUID propertyId,
			@PathVariable UUID id, @Valid @RequestBody(required = false) OwnerPortalDtos.DecisionRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return approvalService.reject(propertyId, id, request == null ? null : request.note(), principal);
	}
}
