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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Security deposit held against a lease. Deposits are a liability, not income; Phase 4 will
 * journal movements to the segregated deposit ledger.
 */
@Entity
@Table(name = "deposit")
@Getter
@Setter
@NoArgsConstructor
public class Deposit {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "amount_held", nullable = false, precision = 19, scale = 4)
	private BigDecimal amountHeld;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DepositStatus status;

	@Column(name = "received_on", nullable = false)
	private LocalDate receivedOn;

	@Column(name = "refund_due_on", nullable = false)
	private LocalDate refundDueOn;

	@Column(name = "refunded_on")
	private LocalDate refundedOn;

	@Column(length = 100)
	private String reference;

	@Column(name = "deductions_total", nullable = false, precision = 19, scale = 4)
	private BigDecimal deductionsTotal = BigDecimal.ZERO;

	@Column(name = "refund_amount", precision = 19, scale = 4)
	private BigDecimal refundAmount;

	@Column(name = "disposed_on")
	private LocalDate disposedOn;

	@Column(name = "refund_reference", length = 100)
	private String refundReference;

	/** What the tenant gets back: the itemized refund once disposed, otherwise everything held. */
	public BigDecimal refundable() {
		return refundAmount != null ? refundAmount : amountHeld;
	}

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
			status = DepositStatus.HELD;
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
