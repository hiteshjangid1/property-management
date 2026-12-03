package com.propertymanagement.portfolio.domain;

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
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Management-fee terms for a property (owner-specific when {@code ownerId} is set).
 * The fee is taxable at GST; residential rent itself is outside GST.
 */
@Entity
@Table(name = "fee_agreement")
@Getter
@Setter
@NoArgsConstructor
public class FeeAgreement {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "owner_id")
	private UUID ownerId;

	@Enumerated(EnumType.STRING)
	@Column(name = "fee_type", nullable = false, length = 40)
	private FeeType feeType;

	/** Percentage points for PERCENT_OF_COLLECTION, otherwise a rupee amount. */
	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal rate;

	@Column(name = "minimum_fee", nullable = false, precision = 19, scale = 4)
	private BigDecimal minimumFee = BigDecimal.ZERO;

	@Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
	private BigDecimal gstRate = new BigDecimal("18.00");

	@Column(name = "approval_threshold", nullable = false, precision = 19, scale = 4)
	private BigDecimal approvalThreshold = new BigDecimal("10000");

	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "effective_to")
	private LocalDate effectiveTo;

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
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public boolean isActiveOn(LocalDate date) {
		return !effectiveFrom.isAfter(date) && (effectiveTo == null || !effectiveTo.isBefore(date));
	}

	public boolean overlaps(LocalDate from, LocalDate to) {
		LocalDate otherEnd = to == null ? LocalDate.MAX : to;
		LocalDate thisEnd = effectiveTo == null ? LocalDate.MAX : effectiveTo;
		return !effectiveFrom.isAfter(otherEnd) && !thisEnd.isBefore(from);
	}

	/**
	 * Fee before GST for a collection period.
	 *
	 * @param collectedAmount rent collected in the period (used by percentage agreements)
	 * @param unitCount       managed units in the period (used by per-unit agreements)
	 */
	public BigDecimal calculateFee(BigDecimal collectedAmount, int unitCount) {
		BigDecimal collected = collectedAmount == null ? BigDecimal.ZERO : collectedAmount;
		BigDecimal units = BigDecimal.valueOf(Math.max(0, unitCount));
		BigDecimal fee = switch (feeType) {
			case PERCENT_OF_COLLECTION -> collected.multiply(rate).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
			case FLAT_PER_UNIT -> rate.multiply(units);
			case FLAT_MONTHLY -> rate;
		};
		if (minimumFee != null && fee.compareTo(minimumFee) < 0) {
			fee = minimumFee;
		}
		return fee.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
	}

	public BigDecimal gstOn(BigDecimal fee) {
		BigDecimal base = fee == null ? BigDecimal.ZERO : fee;
		return base.multiply(gstRate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
	}
}
