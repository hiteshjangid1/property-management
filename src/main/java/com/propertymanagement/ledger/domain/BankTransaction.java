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

/** A line from an imported bank statement. Positive amounts are credits (deposits) to the bank. */
@Entity
@Table(name = "bank_transaction")
@Getter
@Setter
@NoArgsConstructor
public class BankTransaction {

	@Id
	private UUID id;

	@Column(name = "property_id")
	private UUID propertyId;

	@Column(name = "account_code", nullable = false, length = 20)
	private String accountCode;

	@Column(name = "value_date", nullable = false)
	private LocalDate valueDate;

	@Column(nullable = false, length = 500)
	private String description;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Column(length = 100)
	private String reference;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private BankTransactionStatus status;

	@Column(name = "matched_line_id")
	private UUID matchedLineId;

	@Column(name = "matched_at")
	private Instant matchedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = BankTransactionStatus.UNMATCHED;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
