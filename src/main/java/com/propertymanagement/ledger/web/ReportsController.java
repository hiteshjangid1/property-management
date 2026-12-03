package com.propertymanagement.ledger.web;

import com.propertymanagement.ledger.service.ReportsService;
import com.propertymanagement.ledger.web.dto.ReportDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/reports")
public class ReportsController {

	private final ReportsService reportsService;

	public ReportsController(ReportsService reportsService) {
		this.reportsService = reportsService;
	}

	@GetMapping("/rent-roll")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.RentRollResponse rentRoll(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.rentRoll(propertyId, asOf, principal);
	}

	@GetMapping("/deposit-register")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.DepositRegisterResponse depositRegister(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.depositRegister(propertyId, asOf, principal);
	}

	@GetMapping("/aging")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.AgingResponse aging(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.aging(propertyId, asOf, principal);
	}

	@GetMapping("/cash-book")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.CashBookResponse cashBook(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.cashBook(propertyId, from, to, principal);
	}

	@GetMapping("/fy-summary")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.FySummaryResponse fySummary(@PathVariable UUID propertyId,
			@RequestParam(required = false) String fy,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.fySummary(propertyId, fy, principal);
	}

	@GetMapping("/tds-register")
	@PreAuthorize("hasAuthority('report:read')")
	public ReportDtos.TdsRegisterResponse tdsRegister(@PathVariable UUID propertyId,
			@RequestParam(required = false) String fy,
			@AuthenticationPrincipal UserPrincipal principal) {
		return reportsService.tdsRegister(propertyId, fy, principal);
	}
}
