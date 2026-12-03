package com.propertymanagement.consent.domain;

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
 * A DPDP Act 2023 consent record. Consent is append-only in spirit: withdrawal stamps the
 * record rather than deleting it so the company can prove what notice the person accepted.
 */
@Entity
@Table(name = "consent_record")
@Getter
@Setter
@NoArgsConstructor
public class ConsentRecord {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ConsentPurpose purpose;

	@Column(name = "notice_version", nullable = false, length = 50)
	private String noticeVersion;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ConsentChannel channel;

	@Column(name = "granted_at", nullable = false)
	private Instant grantedAt;

	@Column(name = "withdrawn_at")
	private Instant withdrawnAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (grantedAt == null) {
			grantedAt = now;
		}
		if (createdAt == null) {
			createdAt = now;
		}
	}

	public boolean isActive() {
		return withdrawnAt == null;
	}
}
