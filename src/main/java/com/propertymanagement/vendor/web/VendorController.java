package com.propertymanagement.vendor.web;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.web.dto.DocumentDtos;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.VendorStatus;
import com.propertymanagement.vendor.service.VendorService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/vendors")
public class VendorController {

	private final VendorService vendorService;

	public VendorController(VendorService vendorService) {
		this.vendorService = vendorService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<VendorDtos.VendorResponse> list(@PathVariable UUID propertyId,
			@RequestParam(required = false) VendorStatus status,
			@AuthenticationPrincipal UserPrincipal principal) {
		return vendorService.list(propertyId, status, principal).stream()
				.map(VendorDtos.VendorResponse::from)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.VendorResponse create(@PathVariable UUID propertyId,
			@Valid @RequestBody VendorDtos.CreateVendorRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.VendorResponse.from(vendorService.create(propertyId, request, principal));
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('property:read')")
	public VendorDtos.VendorResponse detail(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.VendorResponse.from(vendorService.detail(propertyId, id, principal));
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.VendorResponse update(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody VendorDtos.UpdateVendorRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.VendorResponse.from(vendorService.update(propertyId, id, request, principal));
	}

	@PostMapping("/{id}/kyc")
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.VendorResponse kyc(@PathVariable UUID propertyId, @PathVariable UUID id,
			@Valid @RequestBody VendorDtos.KycRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return VendorDtos.VendorResponse.from(vendorService.updateKyc(propertyId, id, request, principal));
	}

	@GetMapping("/{id}/documents")
	@PreAuthorize("hasAuthority('property:read')")
	public List<DocumentDtos.DocumentResponse> documents(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return vendorService.documents(propertyId, id, principal).stream()
				.map(DocumentDtos.DocumentResponse::from)
				.toList();
	}

	@PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public DocumentDtos.DocumentResponse uploadDocument(@PathVariable UUID propertyId, @PathVariable UUID id,
			@RequestParam("classification") String classification,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		Document document = vendorService.uploadDocument(propertyId, id, classification, file, principal);
		return DocumentDtos.DocumentResponse.from(document);
	}

	@PostMapping("/{id}/invite")
	@PreAuthorize("hasAuthority('property:write')")
	public VendorDtos.InviteResponse invite(@PathVariable UUID propertyId, @PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return vendorService.invite(propertyId, id, principal);
	}
}
