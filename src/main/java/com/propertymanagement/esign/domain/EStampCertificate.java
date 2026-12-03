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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** An e-stamp certificate issued for a lease or agreement. */
@Entity
@Table(name = "estamp_certificate")
@Getter
@Setter
@NoArgsConstructor
public class EStampCertificate {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(nullable = false, length = 30)
	private String provider;

	@Column(name = "certificate_no", length = 120)
	private String certificateNo;

	@Column(name = "stamp_duty", nullable = false, precision = 19, scale = 4)
	private BigDecimal stampDuty;

	@Column(length = 60)
	private String state;

	@Column(length = 120)
	private String article;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EStampStatus status;

	@Column(name = "issued_at")
	private Instant issuedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = EStampStatus.ISSUED;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
