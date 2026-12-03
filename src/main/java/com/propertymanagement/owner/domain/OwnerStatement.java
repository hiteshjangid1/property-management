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

/**
 * A month-to-date owner statement for one property and one continuous ownership segment.
 * A mid-month ownership change produces two statements with clipped period dates.
 */
@Entity
@Table(name = "owner_statement")
@Getter
@Setter
@NoArgsConstructor
public class OwnerStatement {

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "period_start", nullable = false)
	private LocalDate periodStart;

	@Column(name = "period_end", nullable = false)
	private LocalDate periodEnd;

	@Column(name = "fy_label", nullable = false, length = 7)
	private String fyLabel;

	@Column(name = "gross_income", nullable = false, precision = 19, scale = 4)
	private BigDecimal grossIncome = BigDecimal.ZERO;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal expenses = BigDecimal.ZERO;

	@Column(name = "management_fee", nullable = false, precision = 19, scale = 4)
	private BigDecimal managementFee = BigDecimal.ZERO;

	@Column(name = "gst_on_fee", nullable = false, precision = 19, scale = 4)
	private BigDecimal gstOnFee = BigDecimal.ZERO;

	@Column(name = "tds_credit", nullable = false, precision = 19, scale = 4)
	private BigDecimal tdsCredit = BigDecimal.ZERO;

	@Column(name = "net_to_owner", nullable = false, precision = 19, scale = 4)
	private BigDecimal netToOwner = BigDecimal.ZERO;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StatementStatus status;

	@Column(name = "generated_at", nullable = false)
	private Instant generatedAt;

	@Column(name = "published_at")
	private Instant publishedAt;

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
			status = StatementStatus.DRAFT;
		}
		if (generatedAt == null) {
			generatedAt = now;
		}
		if (grossIncome == null) {
			grossIncome = BigDecimal.ZERO;
		}
		if (expenses == null) {
			expenses = BigDecimal.ZERO;
		}
		if (managementFee == null) {
			managementFee = BigDecimal.ZERO;
		}
		if (gstOnFee == null) {
			gstOnFee = BigDecimal.ZERO;
		}
		if (tdsCredit == null) {
			tdsCredit = BigDecimal.ZERO;
		}
		if (netToOwner == null) {
			netToOwner = BigDecimal.ZERO;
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
