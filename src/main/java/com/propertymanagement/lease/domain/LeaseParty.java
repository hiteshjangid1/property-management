package com.propertymanagement.lease.domain;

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
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "lease_party")
@Getter
@Setter
@NoArgsConstructor
public class LeaseParty {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "person_id", nullable = false)
	private UUID personId;

	@Enumerated(EnumType.STRING)
	@Column(name = "party_role", nullable = false, length = 30)
	private PartyRole partyRole;

	@Column(name = "portal_access", nullable = false)
	private boolean portalAccess;

	@Column(name = "occupies_from")
	private LocalDate occupiesFrom;

	@Column(name = "occupies_to")
	private LocalDate occupiesTo;

	@Column(name = "police_verification_document_id")
	private UUID policeVerificationDocumentId;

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
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public boolean isTenant() {
		return partyRole == PartyRole.PRIMARY_TENANT || partyRole == PartyRole.CO_TENANT;
	}
}
