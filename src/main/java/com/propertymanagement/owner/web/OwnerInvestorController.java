package com.propertymanagement.owner.web;

import com.propertymanagement.owner.domain.OwnerInvestor;
import com.propertymanagement.owner.service.OwnerDistributionService;
import com.propertymanagement.owner.web.dto.DistributionDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/owners/{ownerId}/investors")
public class OwnerInvestorController {

	private final OwnerDistributionService distributionService;

	public OwnerInvestorController(OwnerDistributionService distributionService) {
		this.distributionService = distributionService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<DistributionDtos.InvestorResponse> list(@PathVariable UUID ownerId) {
		return distributionService.investors(ownerId).stream()
				.map(DistributionDtos.InvestorResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public DistributionDtos.InvestorResponse create(@PathVariable UUID ownerId,
			@Valid @RequestBody DistributionDtos.InvestorRequest request) {
		OwnerInvestor investor = distributionService.addInvestor(ownerId, request);
		return DistributionDtos.InvestorResponse.from(investor);
	}

	@PutMapping("/{investorId}")
	@PreAuthorize("hasAuthority('property:write')")
	public DistributionDtos.InvestorResponse update(@PathVariable UUID ownerId,
			@PathVariable UUID investorId,
			@Valid @RequestBody DistributionDtos.InvestorRequest request) {
		OwnerInvestor investor = distributionService.updateInvestor(ownerId, investorId, request);
		return DistributionDtos.InvestorResponse.from(investor);
	}

	@DeleteMapping("/{investorId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID ownerId, @PathVariable UUID investorId) {
		distributionService.deleteInvestor(ownerId, investorId);
	}
}
