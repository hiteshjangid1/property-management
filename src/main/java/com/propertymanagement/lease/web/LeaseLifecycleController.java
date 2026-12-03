package com.propertymanagement.lease.web;

import com.propertymanagement.lease.service.LeaseLifecycleService;
import com.propertymanagement.lease.web.dto.LeaseDtos;
import com.propertymanagement.lease.web.dto.LifecycleDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/properties/{propertyId}/leases/{leaseId}")
public class LeaseLifecycleController {

	private final LeaseLifecycleService lifecycleService;

	public LeaseLifecycleController(LeaseLifecycleService lifecycleService) {
		this.lifecycleService = lifecycleService;
	}

	@PostMapping("/send-for-signature")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse sendForSignature(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(lifecycleService.sendForSignature(propertyId, leaseId, principal));
	}

	@PostMapping("/revert-to-draft")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse revertToDraft(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(lifecycleService.revertToDraft(propertyId, leaseId, principal));
	}

	@GetMapping("/amendments")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<LifecycleDtos.AmendmentResponse> amendments(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return lifecycleService.amendments(propertyId, leaseId, principal).stream()
				.map(LifecycleDtos.AmendmentResponse::from).toList();
	}

	@PostMapping("/amendments")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LifecycleDtos.AmendmentResponse amend(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody LifecycleDtos.AmendmentRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LifecycleDtos.AmendmentResponse.from(lifecycleService.amend(propertyId, leaseId, request, principal));
	}

	@GetMapping("/terms")
	@PreAuthorize("hasAuthority('lease:read')")
	public LifecycleDtos.TermsResponse terms(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate on,
			@AuthenticationPrincipal UserPrincipal principal) {
		return lifecycleService.termsOn(propertyId, leaseId, on, principal);
	}

	@GetMapping("/renewals")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<LifecycleDtos.RenewalResponse> renewals(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return lifecycleService.renewals(propertyId, leaseId, principal).stream()
				.map(LifecycleDtos.RenewalResponse::from).toList();
	}

	@PostMapping("/renewals")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LifecycleDtos.RenewalResponse offer(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody LifecycleDtos.RenewalRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LifecycleDtos.RenewalResponse.from(lifecycleService.offerRenewal(propertyId, leaseId, request, principal));
	}

	@PostMapping("/renewals/{offerId}/respond")
	@PreAuthorize("hasAuthority('lease:write')")
	public LifecycleDtos.RenewalResponse respond(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID offerId, @Valid @RequestBody LifecycleDtos.RenewalResponseRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LifecycleDtos.RenewalResponse.from(lifecycleService.respondAsStaff(propertyId, leaseId, offerId,
				request.accept(), request.note(), principal));
	}

	@PostMapping("/renewals/{offerId}/withdraw")
	@PreAuthorize("hasAuthority('lease:write')")
	public LifecycleDtos.RenewalResponse withdraw(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID offerId, @AuthenticationPrincipal UserPrincipal principal) {
		return LifecycleDtos.RenewalResponse.from(lifecycleService.withdrawRenewal(propertyId, leaseId, offerId,
				principal));
	}

	@PostMapping("/month-to-month")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse monthToMonth(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(lifecycleService.monthToMonth(propertyId, leaseId, principal));
	}

	@PostMapping("/move-out")
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDtos.LeaseResponse moveOut(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody LifecycleDtos.MoveOutRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return LeaseDtos.LeaseResponse.from(lifecycleService.moveOut(propertyId, leaseId, request, principal));
	}
}
