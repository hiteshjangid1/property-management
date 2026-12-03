package com.propertymanagement.portfolio.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import com.propertymanagement.portfolio.service.UnitImportService;
import com.propertymanagement.portfolio.service.UnitService;
import com.propertymanagement.portfolio.web.dto.UnitDtos;
import com.propertymanagement.portfolio.web.dto.UnitImportDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/units")
public class UnitController {

	private final UnitService unitService;
	private final UnitImportService unitImportService;

	public UnitController(UnitService unitService, UnitImportService unitImportService) {
		this.unitService = unitService;
		this.unitImportService = unitImportService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public PageResponse<UnitDtos.UnitResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) UnitStatus status,
			@PageableDefault(size = 20, sort = "label") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		Page<Unit> page = unitService.list(propertyId, status, pageable, principal);
		return PageResponse.from(page, UnitDtos.UnitResponse::from);
	}

	@GetMapping("/summary")
	@PreAuthorize("hasAuthority('property:read')")
	public Map<UnitStatus, Long> summary(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return unitService.summary(propertyId, principal);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public UnitDtos.UnitResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody UnitDtos.UnitRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitDtos.UnitResponse.from(unitService.create(propertyId, toCommand(request), principal));
	}

	@PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasAuthority('property:write')")
	public UnitImportDtos.UnitImportResponse previewImport(@PathVariable UUID propertyId,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitImportDtos.UnitImportResponse.from(
				unitImportService.preview(propertyId, file, principal));
	}

	@PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public UnitImportDtos.UnitImportResponse importUnits(@PathVariable UUID propertyId,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitImportDtos.UnitImportResponse.from(
				unitImportService.commit(propertyId, file, principal));
	}

	@GetMapping("/{unitId}")
	@PreAuthorize("hasAuthority('property:read')")
	public UnitDtos.UnitResponse get(@PathVariable UUID propertyId, @PathVariable UUID unitId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitDtos.UnitResponse.from(unitService.get(propertyId, unitId, principal));
	}

	@PutMapping("/{unitId}")
	@PreAuthorize("hasAuthority('property:write')")
	public UnitDtos.UnitResponse update(@PathVariable UUID propertyId, @PathVariable UUID unitId,
			@Valid @RequestBody UnitDtos.UnitRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitDtos.UnitResponse.from(unitService.update(propertyId, unitId, toCommand(request), principal));
	}

	@PatchMapping("/{unitId}/status")
	@PreAuthorize("hasAuthority('property:write')")
	public UnitDtos.UnitResponse changeStatus(@PathVariable UUID propertyId, @PathVariable UUID unitId,
			@Valid @RequestBody UnitDtos.UnitStatusRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UnitDtos.UnitResponse.from(unitService.changeStatus(propertyId, unitId, request.status(), principal));
	}

	@DeleteMapping("/{unitId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID unitId,
			@AuthenticationPrincipal UserPrincipal principal) {
		unitService.delete(propertyId, unitId, principal);
	}

	private UnitService.UnitCommand toCommand(UnitDtos.UnitRequest request) {
		return new UnitService.UnitCommand(request.label(), request.buildingId(), request.beds(),
				request.baths(), request.sqft(), request.marketRent(), request.status(), request.furnishing());
	}
}
