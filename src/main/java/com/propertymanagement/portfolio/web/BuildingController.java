package com.propertymanagement.portfolio.web;

import com.propertymanagement.portfolio.domain.Building;
import com.propertymanagement.portfolio.service.BuildingService;
import com.propertymanagement.portfolio.web.dto.BuildingDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/buildings")
public class BuildingController {

	private final BuildingService buildingService;

	public BuildingController(BuildingService buildingService) {
		this.buildingService = buildingService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<BuildingDtos.BuildingResponse> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return buildingService.list(propertyId, principal).stream()
				.map(BuildingDtos.BuildingResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public BuildingDtos.BuildingResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody BuildingDtos.BuildingRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Building building = buildingService.create(propertyId,
				new BuildingService.BuildingCommand(request.name(), request.floors(), request.yearBuilt()),
				principal);
		return BuildingDtos.BuildingResponse.from(building);
	}

	@PutMapping("/{buildingId}")
	@PreAuthorize("hasAuthority('property:write')")
	public BuildingDtos.BuildingResponse update(@PathVariable UUID propertyId, @PathVariable UUID buildingId,
			@Valid @RequestBody BuildingDtos.BuildingRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Building building = buildingService.update(propertyId, buildingId,
				new BuildingService.BuildingCommand(request.name(), request.floors(), request.yearBuilt()),
				principal);
		return BuildingDtos.BuildingResponse.from(building);
	}

	@DeleteMapping("/{buildingId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID buildingId,
			@AuthenticationPrincipal UserPrincipal principal) {
		buildingService.delete(propertyId, buildingId, principal);
	}
}
