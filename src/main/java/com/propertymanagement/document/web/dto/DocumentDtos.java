package com.propertymanagement.document.web.dto;

import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.domain.DocumentClassification;

import java.time.Instant;
import java.util.UUID;

public final class DocumentDtos {

	private DocumentDtos() {
	}

	public record DocumentResponse(UUID id, UUID propertyId, DocumentClassification classification,
			String fileName, String mimeType, long sizeBytes, String checksum, int version, UUID uploadedBy,
			Instant createdAt) {

		public static DocumentResponse from(Document document) {
			return new DocumentResponse(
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
