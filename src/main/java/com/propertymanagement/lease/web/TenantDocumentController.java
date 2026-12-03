package com.propertymanagement.lease.web;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.lease.service.TenantPortalService;
import com.propertymanagement.lease.web.dto.LeaseDocumentDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/portal/leases/{leaseId}/documents")
public class TenantDocumentController {

	private final TenantPortalService tenantPortalService;
	private final DocumentService documentService;

	public TenantDocumentController(TenantPortalService tenantPortalService,
			DocumentService documentService) {
		this.tenantPortalService = tenantPortalService;
		this.documentService = documentService;
	}

	@GetMapping
	public List<LeaseDocumentDtos.LeaseDocumentResponse> list(@PathVariable UUID leaseId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		return documentService.listFor(Document.OWNER_LEASE, leaseId).stream()
				.map(LeaseDocumentDtos.LeaseDocumentResponse::from)
				.toList();
	}

	@GetMapping("/{documentId}/download")
	public ResponseEntity<byte[]> download(@PathVariable UUID leaseId, @PathVariable UUID documentId,
			@AuthenticationPrincipal UserPrincipal principal) {
		tenantPortalService.requireLease(principal.id(), leaseId);
		DocumentService.DocumentDownload download =
				documentService.downloadFor(Document.OWNER_LEASE, leaseId, documentId);
		Document document = download.document();
		String disposition = ContentDisposition.attachment()
				.filename(document.getFileName(), StandardCharsets.UTF_8)
				.build()
				.toString();
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition)
				.contentType(MediaType.parseMediaType(document.getMimeType()))
				.contentLength(download.content().length)
				.body(download.content());
	}
}
