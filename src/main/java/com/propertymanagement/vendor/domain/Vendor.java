package com.propertymanagement.vendor.domain;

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
@Table(name = "vendor")
@Getter
@Setter
@NoArgsConstructor
public class Vendor {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "legal_name", nullable = false, length = 255)
	private String legalName;

	@Column(name = "contact_name", length = 255)
	private String contactName;

	@Column(length = 20)
	private String phone;

	@Column(length = 255)
	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private VendorCategory category;

	@Column(length = 10)
	private String pan;

	@Column(length = 15)
	private String gstin;

	@Enumerated(EnumType.STRING)
	@Column(name = "kyc_status", nullable = false, length = 20)
	private VendorKycStatus kycStatus;

	@Column(name = "insurance_expiry")
	private LocalDate insuranceExpiry;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private VendorStatus status;

	@Column
	private Integer rating;

	@Column(length = 2000)
	private String notes;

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
		if (kycStatus == null) {
			kycStatus = VendorKycStatus.PENDING;
		}
		if (status == null) {
			status = VendorStatus.ACTIVE;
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

	public boolean isActive() {
		return status == VendorStatus.ACTIVE;
	}
}
