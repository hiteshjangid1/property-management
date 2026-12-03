package com.propertymanagement.vendor.web;

import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.AssetService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/assets")
public class AssetController {

	private final AssetService assetService;

	public AssetController(AssetService assetService) {
		this.assetService = assetService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<VendorDtos.AssetResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) UUID unitId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return assetService.list(propertyId, unitId, principal).stream()
				.map(VendorDtos.AssetResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.AssetResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody VendorDtos.AssetRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.AssetResponse.from(assetService.create(propertyId, request, principal));
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.AssetResponse update(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody VendorDtos.AssetRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.AssetResponse.from(assetService.update(propertyId, id, request, principal));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		assetService.delete(propertyId, id, principal);
	}
}
