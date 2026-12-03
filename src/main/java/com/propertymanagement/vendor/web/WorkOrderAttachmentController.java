package com.propertymanagement.vendor.web;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.service.DocumentService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.WorkOrderAttachmentService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/work-orders/{workOrderId}/attachments")
public class WorkOrderAttachmentController {

	private final WorkOrderAttachmentService attachmentService;

	public WorkOrderAttachmentController(WorkOrderAttachmentService attachmentService) {
		this.attachmentService = attachmentService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public List<VendorDtos.AttachmentResponse> list(@PathVariable UUID propertyId,
			@PathVariable UUID workOrderId, @AuthenticationPrincipal UserPrincipal principal) {
		return attachmentService.list(propertyId, workOrderId, principal);
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('workorder:write')")
	public VendorDtos.AttachmentResponse upload(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserPrincipal principal) {
		return attachmentService.upload(propertyId, workOrderId, file, principal);
	}

	@GetMapping("/{documentId}/download")
	@PreAuthorize("hasAuthority('workorder:read')")
	public ResponseEntity<byte[]> download(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@PathVariable UUID documentId, @AuthenticationPrincipal UserPrincipal principal) {
		DocumentService.DocumentDownload download =
				attachmentService.download(propertyId, workOrderId, documentId, principal);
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
	@PreAuthorize("hasAuthority('workorder:write')")
	public void delete(@PathVariable UUID propertyId, @PathVariable UUID workOrderId,
			@PathVariable UUID documentId, @AuthenticationPrincipal UserPrincipal principal) {
		attachmentService.delete(propertyId, workOrderId, documentId, principal);
	}
}
