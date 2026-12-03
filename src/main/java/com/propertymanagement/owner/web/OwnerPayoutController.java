package com.propertymanagement.owner.web;

import com.propertymanagement.owner.service.OwnerPayoutService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/owners/{ownerId}/payouts")
public class OwnerPayoutController {

	private final OwnerPayoutService payoutService;

	public OwnerPayoutController(OwnerPayoutService payoutService) {
		this.payoutService = payoutService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<OwnerPortalDtos.PayoutResponse> list(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @AuthenticationPrincipal UserPrincipal principal) {
		return payoutService.list(propertyId, ownerId, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.PayoutResponse create(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@Valid @RequestBody OwnerPortalDtos.PayoutRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return payoutService.create(propertyId, ownerId, request, principal);
	}

	@PostMapping("/{id}/pay")
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.PayoutResponse pay(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@PathVariable UUID id, @Valid @RequestBody OwnerPortalDtos.PayPayoutRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return payoutService.pay(propertyId, id, request, principal);
	}

	@PostMapping("/{id}/cancel")
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.PayoutResponse cancel(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@PathVariable UUID id, @AuthenticationPrincipal UserPrincipal principal) {
		return payoutService.cancel(propertyId, id, principal);
	}
}
