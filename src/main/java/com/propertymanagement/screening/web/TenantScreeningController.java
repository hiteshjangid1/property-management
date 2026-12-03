package com.propertymanagement.screening.web;

import com.propertymanagement.screening.service.TenantScreeningService;
import com.propertymanagement.screening.web.dto.ScreeningDtos;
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
@RequestMapping("/api/v1/properties/{propertyId}/leases/{leaseId}/screening")
public class TenantScreeningController {

	private final TenantScreeningService screeningService;

	public TenantScreeningController(TenantScreeningService screeningService) {
		this.screeningService = screeningService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public ScreeningDtos.ReportResponse screen(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody(required = false) ScreeningDtos.ScreenRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return screeningService.screen(propertyId, leaseId, request, principal);
	}

	@GetMapping
	@PreAuthorize("hasAuthority('lease:read')")
	public List<ScreeningDtos.ReportResponse> list(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return screeningService.list(propertyId, leaseId, principal);
	}
}
