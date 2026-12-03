package com.propertymanagement.screening.domain;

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

/** A credit/employment screening report for a tenant, stored against the consent that allowed it. */
@Entity
@Table(name = "screening_report")
@Getter
@Setter
@NoArgsConstructor
public class ScreeningReport {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "person_id")
	private UUID personId;

	@Column(nullable = false, length = 30)
	private String provider;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ScreeningStatus status;

	private Integer score;

	@Column(length = 30)
	private String recommendation;

	@Column(length = 4000)
	private String summary;

	@Column(name = "consent_record_id")
	private UUID consentRecordId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = ScreeningStatus.PENDING;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
