package com.propertymanagement.esign.domain;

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

/** An e-sign envelope request. The provider reference is stored so status can be reconciled. */
@Entity
@Table(name = "esign_request")
@Getter
@Setter
@NoArgsConstructor
public class ESignRequest {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "document_id")
	private UUID documentId;

	@Column(nullable = false, length = 30)
	private String provider;

	@Column(name = "envelope_id", length = 120)
	private String envelopeId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ESignStatus status;

	@Column(length = 2000)
	private String signers;

	@Column(name = "requested_by")
	private UUID requestedBy;

	@Column(name = "requested_at", nullable = false)
	private Instant requestedAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = ESignStatus.REQUESTED;
		}
		if (requestedAt == null) {
			requestedAt = Instant.now();
		}
	}
}
