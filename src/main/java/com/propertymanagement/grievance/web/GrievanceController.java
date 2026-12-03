package com.propertymanagement.grievance.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.grievance.domain.GrievanceStatus;
import com.propertymanagement.grievance.service.GrievanceService;
import com.propertymanagement.grievance.web.dto.GrievanceDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1")
public class GrievanceController {

	private final GrievanceService grievanceService;

	public GrievanceController(GrievanceService grievanceService) {
		this.grievanceService = grievanceService;
	}

	@PostMapping("/grievances")
	@ResponseStatus(HttpStatus.CREATED)
	public GrievanceDtos.Response create(@Valid @RequestBody GrievanceDtos.CreateRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		var grievance = grievanceService.create(request, principal);
		return GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now()));
	}

	@GetMapping("/grievances")
	public PageResponse<GrievanceDtos.Response> mine(
			@PageableDefault(size = 20) Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(grievanceService.mine(principal, pageable),
				grievance -> GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now())));
	}

	@GetMapping("/grievances/{id}")
	public GrievanceDtos.Response myDetail(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		var grievance = grievanceService.myDetail(id, principal);
		return GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now()));
	}

	@GetMapping("/properties/{propertyId}/grievances")
	@PreAuthorize("hasAuthority('property:read')")
	public PageResponse<GrievanceDtos.Response> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) GrievanceStatus status,
			@PageableDefault(size = 20) Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(grievanceService.list(propertyId, status, principal, pageable),
				grievance -> GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now())));
	}

	@GetMapping("/properties/{propertyId}/grievances/overdue")
	@PreAuthorize("hasAuthority('property:read')")
	public List<GrievanceDtos.Response> overdue(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return grievanceService.overdue(propertyId, asOf, principal).stream()
				.map(grievance -> GrievanceDtos.Response.from(grievance, true))
				.toList();
	}

	@GetMapping("/properties/{propertyId}/grievances/{id}")
	@PreAuthorize("hasAuthority('property:read')")
	public GrievanceDtos.Response detail(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		var grievance = grievanceService.detail(propertyId, id, principal);
		return GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now()));
	}

	@PutMapping("/properties/{propertyId}/grievances/{id}")
	@PreAuthorize("hasAuthority('property:write')")
	public GrievanceDtos.Response update(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody GrievanceDtos.UpdateRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		var grievance = grievanceService.update(propertyId, id, request, principal);
		return GrievanceDtos.Response.from(grievance, grievance.isOverdue(LocalDate.now()));
	}
}
