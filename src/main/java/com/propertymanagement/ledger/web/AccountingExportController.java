package com.propertymanagement.ledger.web;

import com.propertymanagement.ledger.service.AccountingExportService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/accounting-export")
public class AccountingExportController {

	private final AccountingExportService exportService;

	public AccountingExportController(AccountingExportService exportService) {
		this.exportService = exportService;
	}

	@GetMapping("/tally")
	@PreAuthorize("hasAuthority('ledger:read')")
	public ResponseEntity<byte[]> tally(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@AuthenticationPrincipal UserPrincipal principal) {
		return download(exportService.tally(propertyId, from, to, principal));
	}

	@GetMapping("/zoho")
	@PreAuthorize("hasAuthority('ledger:read')")
	public ResponseEntity<byte[]> zoho(@PathVariable UUID propertyId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@AuthenticationPrincipal UserPrincipal principal) {
		return download(exportService.zoho(propertyId, from, to, principal));
	}

	private ResponseEntity<byte[]> download(AccountingExportService.Download download) {
		String disposition = ContentDisposition.attachment()
				.filename(download.fileName(), StandardCharsets.UTF_8)
				.build()
				.toString();
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition)
				.contentType(MediaType.parseMediaType(download.contentType()))
				.contentLength(download.content().length)
				.body(download.content());
	}
}
