package com.propertymanagement.document.web;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.document.web.dto.DocumentDtos;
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
@RequestMapping("/api/v1/properties/{propertyId}/documents")
public class DocumentController {

	private final DocumentService documentService;

	public DocumentController(DocumentService documentService) {
		this.documentService = documentService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('property:read')")
	public List<DocumentDtos.DocumentResponse> list(@PathVariable UUID propertyId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return documentService.list(propertyId, principal).stream()
				.map(DocumentDtos.DocumentResponse::from)
				.toList();
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('property:write')")
	public DocumentDtos.DocumentResponse upload(@PathVariable UUID propertyId,
			@RequestParam("classification") String classification,
			@RequestPart("file") MultipartFile file,
			@AuthenticationPrincipal UserPrincipal principal) {
		return DocumentDtos.DocumentResponse.from(
				documentService.upload(propertyId, classification, file, principal));
	}

	@GetMapping("/{documentId}/download")
	@PreAuthorize("hasAuthority('property:read')")
	public ResponseEntity<byte[]> download(@PathVariable UUID propertyId, @PathVariable UUID documentId,
			@AuthenticationPrincipal UserPrincipal principal) {
		DocumentService.DocumentDownload download = documentService.download(propertyId, documentId, principal);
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
	@PreAuthorize("hasAuthority('property:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID documentId,
			@AuthenticationPrincipal UserPrincipal principal) {
		documentService.delete(propertyId, documentId, principal);
	}
}
