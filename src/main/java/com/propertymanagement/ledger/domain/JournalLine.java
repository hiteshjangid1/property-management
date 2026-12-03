package com.propertymanagement.ledger.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "journal_line")
@Getter
@Setter
@NoArgsConstructor
public class JournalLine {

	@Id
	private UUID id;

	@Column(name = "entry_id", nullable = false)
	private UUID entryId;

	@Column(name = "account_id", nullable = false)
	private UUID accountId;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal debit = BigDecimal.ZERO;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal credit = BigDecimal.ZERO;

	@Column(length = 500)
	private String description;

	@Column(name = "property_id")
	private UUID propertyId;

	@Column(name = "lease_id")
	private UUID leaseId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (debit == null) {
			debit = BigDecimal.ZERO;
		}
		if (credit == null) {
			credit = BigDecimal.ZERO;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
