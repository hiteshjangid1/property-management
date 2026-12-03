package com.propertymanagement.owner.web;

import com.propertymanagement.owner.domain.ExpenseApprovalStatus;
import com.propertymanagement.owner.service.OwnerPortalService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

/**
 * Owner self-service. The owner is resolved from the signed-in user, so no staff role or property
 * scope is required; every lookup is filtered by the linked owner record.
 */
@RestController
@RequestMapping("/api/v1/portal/owner")
public class OwnerPortalController {

	private final OwnerPortalService portalService;

	public OwnerPortalController(OwnerPortalService portalService) {
		this.portalService = portalService;
	}

	@GetMapping("/portfolio")
	public OwnerPortalDtos.PortfolioResponse portfolio(@AuthenticationPrincipal UserPrincipal principal) {
		return portalService.portfolio(principal);
	}

	@GetMapping("/statements")
	public List<OwnerPortalDtos.StatementSummary> statements(@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam(required = false) String fy) {
		return portalService.statements(principal, fy);
	}

	@GetMapping("/statements/{id}")
	public OwnerPortalDtos.StatementDetail statement(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id) {
		return portalService.statement(principal, id);
	}

	@GetMapping("/statements/{id}/pdf")
	public ResponseEntity<byte[]> statementPdf(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id) {
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_PDF)
				.header("Content-Disposition", "inline; filename=\"owner-statement-" + id + ".pdf\"")
				.body(portalService.statementPdf(principal, id));
	}

	@GetMapping("/statements/{id}/lines/{lineId}")
	public OwnerPortalDtos.LineSourceResponse lineSource(@AuthenticationPrincipal UserPrincipal principal,
			@PathVariable UUID id, @PathVariable UUID lineId) {
		return portalService.lineSource(principal, id, lineId);
	}

	@GetMapping("/payouts")
	public List<OwnerPortalDtos.PayoutResponse> payouts(@AuthenticationPrincipal UserPrincipal principal) {
		return portalService.payouts(principal);
	}

	@GetMapping("/expense-approvals")
	public List<OwnerPortalDtos.ExpenseApprovalResponse> expenseApprovals(
			@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam(required = false) ExpenseApprovalStatus status) {
		return portalService.expenseApprovals(principal, status);
	}

	@PostMapping("/expense-approvals/{id}/approve")
	public OwnerPortalDtos.ExpenseApprovalResponse approveExpense(
			@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id,
			@Valid @RequestBody(required = false) OwnerPortalDtos.DecisionRequest request) {
		return portalService.decideExpense(principal, id, ExpenseApprovalStatus.APPROVED,
				request == null ? null : request.note());
	}

	@PostMapping("/expense-approvals/{id}/reject")
	public OwnerPortalDtos.ExpenseApprovalResponse rejectExpense(
			@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id,
			@Valid @RequestBody(required = false) OwnerPortalDtos.DecisionRequest request) {
		return portalService.decideExpense(principal, id, ExpenseApprovalStatus.REJECTED,
				request == null ? null : request.note());
	}

	@GetMapping("/year-end")
	public OwnerPortalDtos.YearEndResponse yearEnd(@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam(required = false) String fy) {
		return portalService.yearEnd(principal, fy);
	}

	@GetMapping("/year-end/pdf")
	public ResponseEntity<byte[]> yearEndPdf(@AuthenticationPrincipal UserPrincipal principal,
			@RequestParam(required = false) String fy) {
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_PDF)
				.header("Content-Disposition", "inline; filename=\"owner-year-end.pdf\"")
				.body(portalService.yearEndPdf(principal, fy));
	}
}
