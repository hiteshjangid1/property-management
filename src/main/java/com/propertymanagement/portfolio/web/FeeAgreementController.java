package com.propertymanagement.portfolio.web;

import com.propertymanagement.portfolio.domain.FeeAgreement;
import com.propertymanagement.portfolio.service.FeeAgreementService;
import com.propertymanagement.portfolio.web.dto.FeeAgreementDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/fee-agreements")
public class FeeAgreementController {

	private final FeeAgreementService feeAgreementService;

	public FeeAgreementController(FeeAgreementService feeAgreementService) {
		this.feeAgreementService = feeAgreementService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('finance:read')")
	public List<FeeAgreementDtos.FeeAgreementResponse> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return feeAgreementService.list(propertyId, principal).stream()
				.map(FeeAgreementDtos.FeeAgreementResponse::from)
				.toList();
	}

	@GetMapping("/active")
	@PreAuthorize("hasAuthority('finance:read')")
	public List<FeeAgreementDtos.FeeAgreementResponse> active(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate on,
			@AuthenticationPrincipal UserPrincipal principal) {
		return feeAgreementService.active(propertyId, on, principal).stream()
				.map(FeeAgreementDtos.FeeAgreementResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('finance:write')")
	public FeeAgreementDtos.FeeAgreementResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody FeeAgreementDtos.FeeAgreementRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		FeeAgreement agreement = feeAgreementService.create(propertyId, toCommand(request), principal);
		return FeeAgreementDtos.FeeAgreementResponse.from(agreement);
	}

	@PutMapping("/{agreementId}")
	@PreAuthorize("hasAuthority('finance:write')")
	public FeeAgreementDtos.FeeAgreementResponse update(@PathVariable UUID propertyId,
			@PathVariable UUID agreementId, @Valid @RequestBody FeeAgreementDtos.FeeAgreementRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		FeeAgreement agreement = feeAgreementService.update(propertyId, agreementId, toCommand(request),
				principal);
		return FeeAgreementDtos.FeeAgreementResponse.from(agreement);
	}

	@DeleteMapping("/{agreementId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('finance:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID agreementId,
			@AuthenticationPrincipal UserPrincipal principal) {
		feeAgreementService.delete(propertyId, agreementId, principal);
	}

	private FeeAgreementService.FeeAgreementCommand toCommand(FeeAgreementDtos.FeeAgreementRequest request) {
		return new FeeAgreementService.FeeAgreementCommand(request.ownerId(), request.feeType(),
				request.rate(), request.minimumFee(), request.gstRate(), request.approvalThreshold(),
				request.effectiveFrom(), request.effectiveTo());
	}
}
