package com.propertymanagement.document.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata for a stored document. Bytes are held by the document storage adapter so the
 * backing store can move from the local filesystem to S3 without touching callers.
 */
@Entity
@Table(name = "document")
@Getter
@Setter
@NoArgsConstructor
public class Document {

	public static final String OWNER_PROPERTY = "Property";
	public static final String OWNER_LEASE = "Lease";
	public static final String OWNER_RECEIPT = "Receipt";
	public static final String OWNER_WORK_ORDER = "WorkOrder";
	public static final String OWNER_VENDOR = "Vendor";

	@Id
	private UUID id;

	@Column(name = "owner_type", nullable = false, length = 30)
	private String ownerType;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private DocumentClassification classification;

	@Column(name = "file_name", nullable = false, length = 255)
	private String fileName;

	@Column(name = "storage_key", nullable = false, length = 512)
	private String storageKey;

	@Column(name = "mime_type", nullable = false, length = 100)
	private String mimeType;

	@Column(name = "size_bytes", nullable = false)
	private long sizeBytes;

	@Column(nullable = false, length = 64)
	private String checksum;

	@Column(nullable = false)
	private int version = 1;

	@Column(name = "uploaded_by")
	private UUID uploadedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
		if (version <= 0) {
			version = 1;
		}
	}
}
