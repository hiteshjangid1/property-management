package com.propertymanagement.ledger.domain;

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
import java.time.LocalDate;
import java.util.UUID;

/** A reconciled opening-balance import posted during the data-migration dry run. */
@Entity
@Table(name = "opening_balance_import")
@Getter
@Setter
@NoArgsConstructor
public class OpeningBalanceImport {

	@Id
	private UUID id;

	@Column(name = "property_id")
	private UUID propertyId;

	@Column(name = "as_on", nullable = false)
	private LocalDate asOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OpeningBalanceStatus status;

	@Column(name = "row_count", nullable = false)
	private int rowCount;

	@Column(name = "total_debit", nullable = false, precision = 19, scale = 4)
	private BigDecimal totalDebit;

	@Column(name = "total_credit", nullable = false, precision = 19, scale = 4)
	private BigDecimal totalCredit;

	@Column(name = "journal_entry_id")
	private UUID journalEntryId;

	@Column(name = "created_by")
	private UUID createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = OpeningBalanceStatus.POSTED;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
