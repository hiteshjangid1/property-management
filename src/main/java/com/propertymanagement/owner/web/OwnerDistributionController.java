package com.propertymanagement.owner.web;

import com.propertymanagement.owner.service.OwnerDistributionService;
import com.propertymanagement.owner.web.dto.DistributionDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/owners/{ownerId}/distributions")
public class OwnerDistributionController {

	private final OwnerDistributionService distributionService;

	public OwnerDistributionController(OwnerDistributionService distributionService) {
		this.distributionService = distributionService;
	}

	@PostMapping("/payouts/{payoutId}/generate")
	@PreAuthorize("hasAuthority('property:write')")
	public DistributionDtos.GenerateResponse generate(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @PathVariable UUID payoutId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return distributionService.generate(propertyId, ownerId, payoutId, principal);
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<DistributionDtos.DistributionResponse> list(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @AuthenticationPrincipal UserPrincipal principal) {
		return distributionService.list(propertyId, ownerId, principal);
	}

	@PostMapping("/{distributionId}/pay")
	@PreAuthorize("hasAuthority('property:write')")
	public DistributionDtos.DistributionResponse pay(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @PathVariable UUID distributionId,
			@Valid @RequestBody DistributionDtos.PayRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return distributionService.pay(propertyId, ownerId, distributionId, request, principal);
	}
}
