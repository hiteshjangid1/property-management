package com.propertymanagement.portfolio.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.portfolio.web.dto.PropertyDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties")
public class PropertyController {

	private final PropertyService propertyService;

	public PropertyController(PropertyService propertyService) {
		this.propertyService = propertyService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public PageResponse<PropertyDtos.PropertyResponse> list(
			@PageableDefault(size = 20, sort = "createdAt") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		Page<Property> page = propertyService.list(pageable, principal);
		return PageResponse.from(page, PropertyDtos.PropertyResponse::from);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('property:read')")
	public PropertyDtos.PropertyResponse get(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PropertyDtos.PropertyResponse.from(propertyService.get(id, principal));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public PropertyDtos.PropertyResponse create(@Valid @RequestBody PropertyDtos.PropertyRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Property property = propertyService.create(toCommand(request), principal);
		return PropertyDtos.PropertyResponse.from(property);
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAuthority('property:write')")
	public PropertyDtos.PropertyResponse update(@PathVariable UUID id,
			@Valid @RequestBody PropertyDtos.PropertyRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		Property property = propertyService.update(id, toCommand(request), principal);
		return PropertyDtos.PropertyResponse.from(property);
	}

	private PropertyService.PropertyCommand toCommand(PropertyDtos.PropertyRequest request) {
		return new PropertyService.PropertyCommand(
				request.name(),
				request.addressLine1(),
				request.locality(),
				request.city(),
				request.state(),
				request.pinCode(),
				request.propertyType(),
				request.depositMonths(),
				request.dueDay(),
				request.graceDays(),
				request.approvalThreshold(),
				request.lateFeeFlat(),
				request.lateFeePct(),
				request.noticeDays(),
				request.amenities());
	}
}
