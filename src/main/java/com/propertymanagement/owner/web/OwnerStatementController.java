package com.propertymanagement.owner.web;

import com.propertymanagement.owner.service.OwnerStatementService;
import com.propertymanagement.owner.web.dto.OwnerPortalDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/owners/{ownerId}/statements")
public class OwnerStatementController {

	private final OwnerStatementService statementService;

	public OwnerStatementController(OwnerStatementService statementService) {
		this.statementService = statementService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('ledger:read')")
	public List<OwnerPortalDtos.StatementSummary> list(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @RequestParam(required = false) String fy,
			@AuthenticationPrincipal UserPrincipal principal) {
		return statementService.list(propertyId, ownerId, fy, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('ledger:write')")
	public List<OwnerPortalDtos.StatementSummary> generate(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @Valid @RequestBody OwnerPortalDtos.GenerateStatementRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return statementService.generate(propertyId, ownerId, request.period(), principal);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('ledger:read')")
	public OwnerPortalDtos.StatementDetail detail(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@PathVariable UUID id, @AuthenticationPrincipal UserPrincipal principal) {
		return statementService.detail(propertyId, id, principal);
	}

	@PostMapping("/{id}/publish")
	@PreAuthorize("hasAuthority('ledger:write')")
	public OwnerPortalDtos.StatementDetail publish(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@PathVariable UUID id, @AuthenticationPrincipal UserPrincipal principal) {
		return statementService.publish(propertyId, id, principal);
	}

	@GetMapping("/{id}/pdf")
	@PreAuthorize("hasAuthority('ledger:read')")
	public ResponseEntity<byte[]> pdf(@PathVariable UUID propertyId, @PathVariable UUID ownerId,
			@PathVariable UUID id, @AuthenticationPrincipal UserPrincipal principal) {
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_PDF)
				.header("Content-Disposition", "inline; filename=\"owner-statement-" + id + ".pdf\"")
				.body(statementService.pdf(propertyId, id, principal));
	}

	@GetMapping("/{id}/lines/{lineId}")
	@PreAuthorize("hasAuthority('ledger:read')")
	public OwnerPortalDtos.LineSourceResponse lineSource(@PathVariable UUID propertyId,
			@PathVariable UUID ownerId, @PathVariable UUID id, @PathVariable UUID lineId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return statementService.lineSource(propertyId, id, lineId, principal);
	}
}
