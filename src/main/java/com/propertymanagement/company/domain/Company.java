package com.propertymanagement.company.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Single row. The company is the operator of this installation; there is no tenant table.
 */
@Entity
@Table(name = "company")
@Getter
@Setter
@NoArgsConstructor
public class Company {

	@Id
	private UUID id;

	@Column(name = "legal_name", nullable = false, length = 255)
	private String legalName;

	@Column(length = 20)
	private String gstin;

	@Column(name = "pan_enc", length = 255)
	private String panEnc;

	@Column(length = 500)
	private String address;

	@Column(length = 100)
	private String state;

	@Column(length = 20)
	private String phone;

	@Column(length = 255)
	private String email;

	@Column(name = "logo_key", length = 255)
	private String logoKey;

	@Column(name = "fy_start_month", nullable = false)
	private int fyStartMonth;

	@Column(nullable = false, length = 60)
	private String timezone;

	@Column(nullable = false, length = 3)
	private String currency;

	@Column(name = "bank_accounts", length = 4000)
	private String bankAccounts;

	@Column(name = "signatory_name", length = 255)
	private String signatoryName;

	@Column(name = "signatory_designation", length = 100)
	private String signatoryDesignation;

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
		if (fyStartMonth == 0) {
			fyStartMonth = 4;
		}
		if (timezone == null) {
			timezone = "Asia/Kolkata";
		}
		if (currency == null) {
			currency = "INR";
		}
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
