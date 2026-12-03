package com.propertymanagement.esign.web;

import com.propertymanagement.esign.service.ESignService;
import com.propertymanagement.esign.web.dto.ESignDtos;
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
@RequestMapping("/api/v1/properties/{propertyId}/leases/{leaseId}")
public class ESignController {

	private final ESignService eSignService;

	public ESignController(ESignService eSignService) {
		this.eSignService = eSignService;
	}

	@PostMapping("/esign")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public ESignDtos.ESignResponse request(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody ESignDtos.ESignRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return eSignService.request(propertyId, leaseId, request, principal);
	}

	@GetMapping("/esign")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<ESignDtos.ESignResponse> list(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return eSignService.list(propertyId, leaseId, principal);
	}

	@PostMapping("/esign/{requestId}/complete")
	@PreAuthorize("hasAuthority('lease:write')")
	public ESignDtos.ESignResponse complete(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID requestId, @AuthenticationPrincipal UserPrincipal principal) {
		return eSignService.complete(propertyId, leaseId, requestId, principal);
	}

	@PostMapping("/estamp")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public ESignDtos.EStampResponse issueStamp(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@Valid @RequestBody ESignDtos.EStampRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return eSignService.issueStamp(propertyId, leaseId, request, principal);
	}

	@GetMapping("/estamp")
	@PreAuthorize("hasAuthority('lease:read')")
	public List<ESignDtos.EStampResponse> stamps(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return eSignService.listStamps(propertyId, leaseId, principal);
	}
}
