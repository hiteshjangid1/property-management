package com.propertymanagement.ledger.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.ledger.service.ExportJobService;
import com.propertymanagement.ledger.web.dto.ExportDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exports")
public class ExportController {

	private final ExportJobService exportJobService;

	public ExportController(ExportJobService exportJobService) {
		this.exportJobService = exportJobService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('report:read')")
	public ExportDtos.Response create(@RequestParam(required = false) UUID propertyId,
			@Valid @RequestBody ExportDtos.Request request,
			@AuthenticationPrincipal UserPrincipal principal) {
		return exportJobService.create(propertyId, request, principal);
	}

	@GetMapping
	@PreAuthorize("hasAuthority('report:read')")
	public PageResponse<ExportDtos.Response> list(
			@PageableDefault(size = 50, sort = "createdAt") Pageable pageable,
			@AuthenticationPrincipal UserPrincipal principal) {
		return PageResponse.from(exportJobService.list(pageable, principal), job -> job);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('report:read')")
	public ExportDtos.Response detail(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return exportJobService.detail(id, principal);
	}

	@GetMapping("/{id}/download")
	@PreAuthorize("hasAuthority('report:read')")
	public ResponseEntity<byte[]> download(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		ExportDtos.Download download = exportJobService.download(id, principal);
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(download.fileName()).build().toString())
				.contentType(MediaType.parseMediaType(download.contentType()))
				.body(download.content());
	}
}
