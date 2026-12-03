package com.propertymanagement.portfolio.web;

import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.service.OwnershipService;
import com.propertymanagement.portfolio.web.dto.OwnershipDtos;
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
@RequestMapping("/api/v1/properties/{propertyId}/ownerships")
public class OwnershipController {

	private final OwnershipService ownershipService;

	public OwnershipController(OwnershipService ownershipService) {
		this.ownershipService = ownershipService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<OwnershipDtos.OwnershipResponse> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return ownershipService.list(propertyId, principal).stream()
				.map(OwnershipDtos.OwnershipResponse::from)
				.toList();
	}

	@GetMapping("/summary")
	@PreAuthorize("hasAuthority('property:read')")
	public OwnershipDtos.OwnershipSummaryResponse summary(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate on,
			@AuthenticationPrincipal UserPrincipal principal) {
		return OwnershipDtos.OwnershipSummaryResponse.from(
				ownershipService.summary(propertyId, on, principal));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public OwnershipDtos.OwnershipResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody OwnershipDtos.OwnershipRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Ownership ownership = ownershipService.create(propertyId, toCommand(request), principal);
		return OwnershipDtos.OwnershipResponse.from(ownershipService.view(ownership));
	}

	@PutMapping("/{ownershipId}")
	@PreAuthorize("hasAuthority('property:write')")
	public OwnershipDtos.OwnershipResponse update(@PathVariable UUID propertyId,
			@PathVariable UUID ownershipId, @Valid @RequestBody OwnershipDtos.OwnershipRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Ownership ownership = ownershipService.update(propertyId, ownershipId, toCommand(request), principal);
		return OwnershipDtos.OwnershipResponse.from(ownershipService.view(ownership));
	}

	@DeleteMapping("/{ownershipId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID ownershipId,
			@AuthenticationPrincipal UserPrincipal principal) {
		ownershipService.delete(propertyId, ownershipId, principal);
	}

	private OwnershipService.OwnershipCommand toCommand(OwnershipDtos.OwnershipRequest request) {
		return new OwnershipService.OwnershipCommand(request.ownerId(), request.unitId(), request.sharePct(),
				request.effectiveFrom(), request.effectiveTo());
	}
}
