package com.propertymanagement.ledger.web;

import com.propertymanagement.ledger.service.ManagementFeeService;
import com.propertymanagement.ledger.web.dto.ManagementFeeDtos;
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
@RequestMapping("/api/v1/properties/{propertyId}/management-fees")
public class ManagementFeeController {

	private final ManagementFeeService managementFeeService;

	public ManagementFeeController(ManagementFeeService managementFeeService) {
		this.managementFeeService = managementFeeService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<ManagementFeeDtos.Response> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return managementFeeService.list(propertyId, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public ManagementFeeDtos.Response issue(@PathVariable UUID propertyId,
			@Valid @RequestBody ManagementFeeDtos.IssueRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return managementFeeService.issue(propertyId, request, principal);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('ledger:read')")
	public ManagementFeeDtos.Response detail(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return managementFeeService.detail(propertyId, id, principal);
	}

	@PostMapping("/{id}/pay")
	@PreAuthorize("hasAuthority('ledger:write')")
	public ManagementFeeDtos.Response pay(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody ManagementFeeDtos.PayRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return managementFeeService.pay(propertyId, id, request, principal);
	}
}
