package com.propertymanagement.document.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.document.domain.Document;
import com.propertymanagement.document.domain.DocumentClassification;
import com.propertymanagement.document.repository.DocumentRepository;
import com.propertymanagement.document.storage.DocumentStorage;
import com.propertymanagement.document.storage.StorageProperties;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentService {

	private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
			"application/pdf",
			"image/jpeg",
			"image/png",
			"image/webp",
			"application/msword",
			"application/vnd.openxmlformats-officedocument.wordprocessingml.document",
			"application/vnd.ms-excel",
			"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
			"application/octet-stream");

	private final DocumentRepository documentRepository;
	private final DocumentStorage documentStorage;
	private final StorageProperties storageProperties;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public DocumentService(DocumentRepository documentRepository, DocumentStorage documentStorage,
			StorageProperties storageProperties, PropertyService propertyService,
			AccessService accessService, AuditService auditService) {
		this.documentRepository = documentRepository;
		this.documentStorage = documentStorage;
		this.storageProperties = storageProperties;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<Document> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return listFor(Document.OWNER_PROPERTY, propertyId);
	}

	@Transactional(readOnly = true)
	public List<Document> listFor(String ownerType, UUID ownerId) {
		return documentRepository.findAllByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(ownerType, ownerId);
	}

	@Transactional
	public Document upload(UUID propertyId, String classification, MultipartFile file,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return uploadFor(Document.OWNER_PROPERTY, propertyId, "properties/" + propertyId,
				classification, file, principal == null ? null : principal.id());
	}

	@Transactional
	public Document uploadFor(String ownerType, UUID ownerId, String storagePrefix, String classification,
			MultipartFile file, UUID uploadedBy) {
		DocumentClassification parsed = parseClassification(classification);
		if (file == null || file.isEmpty()) {
			throw ApiException.badRequest("DOCUMENT_EMPTY", "Choose a non-empty file to upload");
		}
		long maxBytes = storageProperties.getMaxFileSize().toBytes();
		if (file.getSize() > maxBytes) {
			throw ApiException.badRequest("DOCUMENT_TOO_LARGE",
					"Documents must be at most " + storageProperties.getMaxFileSize());
		}
		String mimeType = file.getContentType() == null
				? "application/octet-stream"
				: file.getContentType().toLowerCase(Locale.ROOT);
		if (!ALLOWED_MIME_TYPES.contains(mimeType)) {
			throw ApiException.badRequest("UNSUPPORTED_DOCUMENT_TYPE",
					"Upload a PDF, image or office document");
		}

		byte[] content;
		try {
			content = file.getBytes();
		} catch (IOException ex) {
			throw ApiException.badRequest("DOCUMENT_READ_FAILED", "The upload could not be read");
		}

		String fileName = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
				? "document"
				: file.getOriginalFilename();
		DocumentStorage.StoredObject stored = documentStorage.store(storagePrefix, fileName, content);
		int version = documentRepository
				.findTopByOwnerTypeAndOwnerIdAndClassificationOrderByVersionDesc(ownerType, ownerId, parsed)
				.map(existing -> existing.getVersion() + 1)
				.orElse(1);

		Document document = new Document();
		document.setId(UUID.randomUUID());
		document.setOwnerType(ownerType);
		document.setOwnerId(ownerId);
		document.setClassification(parsed);
		document.setFileName(fileName);
		document.setStorageKey(stored.key());
		document.setMimeType(mimeType);
		document.setSizeBytes(stored.sizeBytes());
		document.setChecksum(stored.checksum());
		document.setVersion(version);
		document.setUploadedBy(uploadedBy);
		try {
			documentRepository.save(document);
		} catch (RuntimeException ex) {
			documentStorage.delete(stored.key());
			throw ex;
		}
		auditService.record("document.uploaded", "Document", document.getId(), null, snapshot(document));
		return document;
	}

	@Transactional(readOnly = true)
	public DocumentDownload download(UUID propertyId, UUID documentId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		return downloadFor(Document.OWNER_PROPERTY, propertyId, documentId);
	}

	@Transactional(readOnly = true)
	public DocumentDownload downloadFor(String ownerType, UUID ownerId, UUID documentId) {
		Document document = require(ownerType, ownerId, documentId);
		byte[] content = documentStorage.load(document.getStorageKey());
		return new DocumentDownload(document, content);
	}

	@Transactional
	public void delete(UUID propertyId, UUID documentId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		deleteFor(Document.OWNER_PROPERTY, propertyId, documentId);
	}

	@Transactional
	public void deleteFor(String ownerType, UUID ownerId, UUID documentId) {
		Document document = require(ownerType, ownerId, documentId);
		auditService.record("document.deleted", "Document", document.getId(), snapshot(document), null);
		documentStorage.delete(document.getStorageKey());
		documentRepository.delete(document);
	}

	private Document require(String ownerType, UUID ownerId, UUID documentId) {
		return documentRepository.findByIdAndOwnerTypeAndOwnerId(documentId, ownerType, ownerId)
				.orElseThrow(() -> ApiException.notFound("DOCUMENT_NOT_FOUND", "Document not found"));
	}

	private DocumentClassification parseClassification(String value) {
		if (value == null || value.isBlank()) {
			throw ApiException.badRequest("DOCUMENT_CLASSIFICATION_REQUIRED",
					"Choose a document classification");
		}
		try {
			return DocumentClassification.valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw ApiException.badRequest("INVALID_DOCUMENT_CLASSIFICATION",
					"Unknown document classification: " + value);
		}
	}

	private Map<String, Object> snapshot(Document document) {
		return AuditService.snapshot(
				"ownerType", document.getOwnerType(),
				"ownerId", document.getOwnerId(),
				"classification", document.getClassification() == null
						? null : document.getClassification().name(),
				"fileName", document.getFileName(),
				"mimeType", document.getMimeType(),
				"sizeBytes", document.getSizeBytes(),
				"checksum", document.getChecksum(),
				"version", document.getVersion());
	}

	public record DocumentDownload(Document document, byte[] content) {
	}
}
