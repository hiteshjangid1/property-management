package com.propertymanagement.owner.domain;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A remittance to an owner, recorded with its bank UTR or other reference. */
@Entity
@Table(name = "owner_payout")
@Getter
@Setter
@NoArgsConstructor
public class OwnerPayout {

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "statement_id")
	private UUID statementId;

	@Column(name = "payout_no", nullable = false, length = 40)
	private String payoutNo;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PayoutMethod method;

	@Column(length = 100)
	private String reference;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PayoutStatus status;

	@Column(name = "scheduled_for")
	private LocalDate scheduledFor;

	@Column(name = "paid_on")
	private LocalDate paidOn;

	@Column(name = "journal_entry_id")
	private UUID journalEntryId;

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
			status = PayoutStatus.SCHEDULED;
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
