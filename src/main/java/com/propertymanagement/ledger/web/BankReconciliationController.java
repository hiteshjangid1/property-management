package com.propertymanagement.ledger.web;

import com.propertymanagement.ledger.domain.BankTransactionStatus;
import com.propertymanagement.ledger.service.BankReconciliationService;
import com.propertymanagement.ledger.web.dto.BankDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}")
public class BankReconciliationController {

	private final BankReconciliationService bankReconciliationService;

	public BankReconciliationController(BankReconciliationService bankReconciliationService) {
		this.bankReconciliationService = bankReconciliationService;
	}

	@GetMapping("/bank-transactions")
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<BankDtos.TransactionResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) BankTransactionStatus status,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.list(propertyId, status, principal);
	}

	@PostMapping("/bank-transactions/import")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public List<BankDtos.TransactionResponse> importTransactions(@PathVariable UUID propertyId,
			@Valid @RequestBody BankDtos.ImportRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.importTransactions(propertyId, request, principal);
	}

	@PostMapping("/bank-transactions/auto-match")
	@PreAuthorize("hasAuthority('ledger:write')")
	public BankDtos.AutoMatchResponse autoMatch(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.autoMatch(propertyId, principal);
	}

	@PostMapping("/bank-transactions/{id}/match")
	@PreAuthorize("hasAuthority('ledger:write')")
	public BankDtos.TransactionResponse match(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody BankDtos.MatchRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.match(propertyId, id, request.journalLineId(), principal);
	}

	@PostMapping("/bank-transactions/{id}/unmatch")
	@PreAuthorize("hasAuthority('ledger:write')")
	public BankDtos.TransactionResponse unmatch(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.unmatch(propertyId, id, principal);
	}

	@GetMapping("/reconciliation/bank")
	@PreAuthorize("hasAuthority('ledger:read')")
	public BankDtos.ReconciliationSummary bankSummary(@PathVariable UUID propertyId,
			@RequestParam(required = false) String accountCode,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.summary(propertyId, accountCode, principal);
	}

	@GetMapping("/reconciliation/deposits")
	@PreAuthorize("hasAuthority('ledger:read')")
	public BankDtos.DepositReconciliation depositReconciliation(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return bankReconciliationService.depositReconciliation(propertyId, principal);
	}
}
