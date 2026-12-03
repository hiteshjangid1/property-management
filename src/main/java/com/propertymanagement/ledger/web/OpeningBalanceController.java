package com.propertymanagement.ledger.web;

import com.propertymanagement.ledger.domain.OpeningBalanceImport;
import com.propertymanagement.ledger.service.OpeningBalanceService;
import com.propertymanagement.ledger.web.dto.OpeningBalanceDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class OpeningBalanceController {

	private final OpeningBalanceService openingBalanceService;

	public OpeningBalanceController(OpeningBalanceService openingBalanceService) {
		this.openingBalanceService = openingBalanceService;
	}

	@PostMapping(value = "/properties/{propertyId}/opening-balances/preview",
			consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasAuthority('ledger:write')")
	public OpeningBalanceDtos.PreviewResponse preview(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOn,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		return openingBalanceService.preview(propertyId, asOn, file, principal);
	}

	@PostMapping(value = "/properties/{propertyId}/opening-balances",
			consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public OpeningBalanceDtos.ImportResponse post(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOn,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		return openingBalanceService.post(propertyId, asOn, file, principal);
	}

	@GetMapping("/opening-balances")
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<OpeningBalanceImport> history(@RequestParam(required = false) UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return openingBalanceService.history(propertyId, principal);
	}
}
