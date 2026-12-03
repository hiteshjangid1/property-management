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
import java.util.UUID;

/**
 * A natural person involved in a lease (tenant, co-tenant, occupant, guarantor).
 * Staff and owners are separate records in Phase 2; unification can happen later without
 * changing the lease contract.
 */
@Entity
@Table(name = "person")
@Getter
@Setter
@NoArgsConstructor
public class Person {

	@Id
	private UUID id;

	@Column(name = "full_name", nullable = false, length = 255)
	private String fullName;

	@Column(length = 255)
	private String email;

	@Column(length = 20)
	private String phone;

	@Enumerated(EnumType.STRING)
	@Column(name = "id_type", length = 30)
	private IdType idType;

	/** KYC identifier, masked in responses; field-level encryption arrives with KMS. */
	@Column(name = "id_number_enc", length = 255)
	private String idNumberEnc;

	@Column(name = "pan_enc", length = 255)
	private String panEnc;

	@Enumerated(EnumType.STRING)
	@Column(name = "police_verification_status", nullable = false, length = 20)
	private PoliceVerificationStatus policeVerificationStatus;

	@Column(name = "user_id")
	private UUID userId;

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
		if (policeVerificationStatus == null) {
			policeVerificationStatus = PoliceVerificationStatus.NOT_REQUIRED;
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

	public boolean hasKyc() {
		return idType != null && idNumberEnc != null && !idNumberEnc.isBlank();
	}
}
