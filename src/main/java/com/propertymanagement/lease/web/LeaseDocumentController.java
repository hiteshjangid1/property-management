package com.propertymanagement.lease.web;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.lease.service.LeaseService;
import com.propertymanagement.lease.web.dto.LeaseDocumentDtos;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/leases/{leaseId}/documents")
public class LeaseDocumentController {

	private final DocumentService documentService;
	private final LeaseService leaseService;

	public LeaseDocumentController(DocumentService documentService, LeaseService leaseService) {
		this.documentService = documentService;
		this.leaseService = leaseService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('lease:read')")
	public List<LeaseDocumentDtos.LeaseDocumentResponse> list(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @AuthenticationPrincipal UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		return documentService.listFor(Document.OWNER_LEASE, leaseId).stream()
				.map(LeaseDocumentDtos.LeaseDocumentResponse::from)
				.toList();
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('lease:write')")
	public LeaseDocumentDtos.LeaseDocumentResponse upload(@PathVariable UUID propertyId,
			@PathVariable UUID leaseId, @RequestParam("classification") String classification,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		Document document = documentService.uploadFor(Document.OWNER_LEASE, leaseId,
				"leases/" + leaseId, classification, file, principal.id());
		return LeaseDocumentDtos.LeaseDocumentResponse.from(document);
	}

	@GetMapping("/{documentId}/download")
	@PreAuthorize("hasAuthority('lease:read')")
	public ResponseEntity<byte[]> download(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID documentId, @AuthenticationPrincipal UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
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

	@DeleteMapping("/{documentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAuthority('lease:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID leaseId,
			@PathVariable UUID documentId, @AuthenticationPrincipal UserPrincipal principal) {
		leaseService.get(propertyId, leaseId, principal);
		documentService.deleteFor(Document.OWNER_LEASE, leaseId, documentId);
	}
}
