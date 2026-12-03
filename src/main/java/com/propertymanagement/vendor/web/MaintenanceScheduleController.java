package com.propertymanagement.vendor.web;

import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.MaintenanceScheduleService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/properties/{propertyId}/maintenance-schedules")
public class MaintenanceScheduleController {

	private final MaintenanceScheduleService scheduleService;

	public MaintenanceScheduleController(MaintenanceScheduleService scheduleService) {
		this.scheduleService = scheduleService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public List<VendorDtos.ScheduleResponse> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return scheduleService.list(propertyId, principal).stream()
				.map(VendorDtos.ScheduleResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.ScheduleResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody VendorDtos.ScheduleRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.ScheduleResponse.from(scheduleService.create(propertyId, request, principal));
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.ScheduleResponse update(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody VendorDtos.ScheduleRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.ScheduleResponse.from(scheduleService.update(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/activate")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.ScheduleResponse activate(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.ScheduleResponse.from(scheduleService.setActive(propertyId, id, true, principal));
	}

	@PostMapping("/{id}/deactivate")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.ScheduleResponse deactivate(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.ScheduleResponse.from(scheduleService.setActive(propertyId, id, false, principal));
	}

	@PostMapping("/generate-due")
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.GenerateDueResponse generateDue(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
			@AuthenticationPrincipal UserPrincipal principal) {
		return scheduleService.generateDue(propertyId, asOf, principal);
	}
}
