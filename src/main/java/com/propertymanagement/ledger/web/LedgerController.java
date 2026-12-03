package com.propertymanagement.ledger.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.ledger.service.LedgerService;
import com.propertymanagement.ledger.web.dto.LedgerDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {

	private final LedgerService ledgerService;

	public LedgerController(LedgerService ledgerService) {
		this.ledgerService = ledgerService;
	}

	@GetMapping("/accounts")
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<LedgerDtos.AccountResponse> accounts(@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.accounts(principal);
	}

	@PostMapping("/accounts")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public LedgerDtos.AccountResponse createAccount(@Valid @RequestBody LedgerDtos.CreateAccountRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.createAccount(request, principal);
	}

	@GetMapping("/journal")
	@PreAuthorize("hasAuthority('ledger:read')")
	public PageResponse<LedgerDtos.JournalEntryResponse> journal(
			@RequestParam(required = false) UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@PageableDefault(size = 50, sort = "entryDate") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(ledgerService.journal(propertyId, from, to, pageable, principal),
				entry -> entry);
	}

	@PostMapping("/journal")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public LedgerDtos.JournalEntryResponse manual(@Valid @RequestBody LedgerDtos.ManualJournalRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.postManual(request, principal);
	}

	@GetMapping("/journal/{id}")
	@PreAuthorize("hasAuthority('ledger:read')")
	public LedgerDtos.JournalEntryResponse entry(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.journalEntry(id, principal);
	}

	@GetMapping("/trial-balance")
	@PreAuthorize("hasAuthority('ledger:read')")
	public LedgerDtos.TrialBalanceResponse trialBalance(
			@RequestParam(required = false) UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.trialBalance(from, to, propertyId, principal);
	}

	@GetMapping("/accounts/{code}/statement")
	@PreAuthorize("hasAuthority('ledger:read')")
	public LedgerDtos.AccountStatementResponse statement(@PathVariable String code,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.statement(code, from, to, principal);
	}

	@GetMapping("/periods")
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<LedgerDtos.PeriodResponse> periods(@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.periods(principal);
	}

	@PostMapping("/periods")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:close')")
	public LedgerDtos.PeriodResponse createPeriod(@Valid @RequestBody LedgerDtos.CreatePeriodRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.createPeriod(request, principal);
	}

	@PostMapping("/periods/{id}/close")
	@PreAuthorize("hasAuthority('ledger:close')")
	public LedgerDtos.PeriodResponse close(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.closePeriod(id, principal);
	}

	@PostMapping("/periods/{id}/reopen")
	@PreAuthorize("hasAuthority('ledger:close')")
	public LedgerDtos.PeriodResponse reopen(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ledgerService.reopenPeriod(id, principal);
	}
}
