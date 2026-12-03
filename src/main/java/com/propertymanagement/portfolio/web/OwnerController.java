package com.propertymanagement.portfolio.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.owner.service.OwnerInvitationService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.service.OwnerService;
import com.propertymanagement.portfolio.web.dto.OwnerDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/owners")
public class OwnerController {

	private final OwnerService ownerService;

	private final OwnerInvitationService ownerInvitationService;

	public OwnerController(OwnerService ownerService, OwnerInvitationService ownerInvitationService) {
		this.ownerService = ownerService;
		this.ownerInvitationService = ownerInvitationService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public PageResponse<OwnerDtos.OwnerResponse> list(@RequestParam(required = false) String search,
			@PageableDefault(size = 20, sort = "legalName") Pageable pageable) {
		Page<Owner> page = ownerService.list(search, pageable);
		return PageResponse.from(page, OwnerDtos.OwnerResponse::from);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('property:read')")
	public OwnerDtos.OwnerResponse get(@PathVariable UUID id) {
		return OwnerDtos.OwnerResponse.from(ownerService.require(id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public OwnerDtos.OwnerResponse create(@Valid @RequestBody OwnerDtos.OwnerRequest request) {
		return OwnerDtos.OwnerResponse.from(ownerService.create(toCommand(request)));
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAuthority('property:write')")
	public OwnerDtos.OwnerResponse update(@PathVariable UUID id,
			@Valid @RequestBody OwnerDtos.OwnerRequest request) {
		return OwnerDtos.OwnerResponse.from(ownerService.update(id, toCommand(request)));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID id) {
		ownerService.delete(id);
	}

	@PostMapping("/{id}/invite")
	@PreAuthorize("hasAuthority('property:write')")
	public OwnerPortalDtos.InviteResponse invite(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ownerInvitationService.invite(id, principal);
	}

	private OwnerService.OwnerCommand toCommand(OwnerDtos.OwnerRequest request) {
		return new OwnerService.OwnerCommand(request.entityType(), request.legalName(), request.contactName(),
				request.email(), request.phone(), request.pan(), request.gstin(), request.payoutDetails(),
				request.status());
	}
}
