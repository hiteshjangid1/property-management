package com.propertymanagement.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * An owner is a legal entity, not a login. Ownership is recorded separately with effective dates.
 */
@Entity
@Table(name = "owner")
@Getter
@Setter
@NoArgsConstructor
public class Owner {

	@Id
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(name = "entity_type", nullable = false, length = 30)
	private OwnerEntityType entityType;

	@Column(name = "legal_name", nullable = false, length = 255)
	private String legalName;

	@Column(name = "contact_name", length = 255)
	private String contactName;

	@Column(length = 255)
	private String email;

	@Column(length = 20)
	private String phone;

	/** PAN is stored from Phase 1; field-level encryption arrives with KMS in a later phase. */
	@Column(name = "pan_enc", length = 255)
	private String panEnc;

	@Column(length = 20)
	private String gstin;

	@Column(name = "payout_details", length = 4000)
	private String payoutDetails;

	/** Portal login linked to this owner. Owners without a login still receive statements. */
	@Column(name = "user_id")
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OwnerStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = OwnerStatus.ACTIVE;
		}
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
