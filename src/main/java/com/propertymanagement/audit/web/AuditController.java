package com.propertymanagement.audit.web;

import com.propertymanagement.audit.domain.AuditEvent;
import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.audit.web.dto.AuditDtos;
import com.propertymanagement.common.api.PageResponse;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit-events")
public class AuditController {

	private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

	private final AuditService auditService;

	public AuditController(AuditService auditService) {
		this.auditService = auditService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('audit:read')")
	public PageResponse<AuditDtos.AuditEventResponse> search(
			@RequestParam(required = false) String entityType,
			@RequestParam(required = false) UUID entityId,
			@RequestParam(required = false) String action,
			@RequestParam(required = false) String actorEmail,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
			@PageableDefault(size = 50, sort = "eventSeq") Pageable pageable) {
		Page<AuditEvent> page = auditService.search(entityType, entityId, action, actorEmail, from, to, pageable);
		return PageResponse.from(page, AuditDtos.AuditEventResponse::from);
	}

	@GetMapping(value = "/export", produces = "text/csv")
	@PreAuthorize("hasAuthority('audit:read')")
	public ResponseEntity<byte[]> export(
			@RequestParam(required = false) String entityType,
			@RequestParam(required = false) UUID entityId,
			@RequestParam(required = false) String action,
			@RequestParam(required = false) String actorEmail,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to)
			throws IOException {
		List<AuditEvent> events = auditService.searchAll(entityType, entityId, action, actorEmail, from, to);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (CSVPrinter printer = new CSVPrinter(new OutputStreamWriter(out, StandardCharsets.UTF_8),
				CSVFormat.DEFAULT.builder()
						.setHeader("eventSeq", "occurredAt", "actorEmail", "action", "entityType",
								"entityId", "requestId", "ip", "beforeState", "afterState", "prevHash",
								"hash")
						.get())) {
			for (AuditEvent event : events) {
				printer.printRecord(
						event.getEventSeq(),
						event.getOccurredAt(),
						event.getActorEmail(),
						event.getAction(),
						event.getEntityType(),
						event.getEntityId(),
						event.getRequestId(),
						event.getIp(),
						event.getBeforeState(),
						event.getAfterState(),
						event.getPrevHash(),
						event.getHash());
			}
		}
		String disposition = ContentDisposition.attachment()
				.filename("audit-events.csv", StandardCharsets.UTF_8)
				.build()
				.toString();
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition)
				.contentType(TEXT_CSV)
				.body(out.toByteArray());
	}

	@GetMapping("/verify")
	@PreAuthorize("hasAuthority('audit:read')")
	public AuditDtos.ChainVerificationResponse verify() {
		AuditService.ChainVerification verification = auditService.verifyChain();
		return new AuditDtos.ChainVerificationResponse(
				verification.valid(), verification.events(), verification.brokenAt());
	}
}
