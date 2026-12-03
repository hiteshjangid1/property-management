package com.propertymanagement.lease.web.dto;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.domain.DocumentClassification;

import java.time.Instant;
import java.util.UUID;

public final class LeaseDocumentDtos {

	private LeaseDocumentDtos() {
	}

	public record LeaseDocumentResponse(UUID id, UUID leaseId, DocumentClassification classification,
			String fileName, String mimeType, long sizeBytes, String checksum, int version,
			UUID uploadedBy, Instant createdAt) {

		public static LeaseDocumentResponse from(Document document) {
			return new LeaseDocumentResponse(
					document.getId(),
					document.getOwnerId(),
					document.getClassification(),
					document.getFileName(),
					document.getMimeType(),
					document.getSizeBytes(),
					document.getChecksum(),
					document.getVersion(),
					document.getUploadedBy(),
					document.getCreatedAt());
		}
	}
}
