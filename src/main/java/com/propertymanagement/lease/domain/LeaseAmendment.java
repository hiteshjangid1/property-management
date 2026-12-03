package com.propertymanagement.lease.domain;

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

/**
 * An effective-dated change to a signed lease. Amendments are append-only: money terms are
 * resolved from the amendment history for each billing period, so past invoices keep the terms
 * that applied when they were issued.
 */
@Entity
@Table(name = "lease_amendment")
@Getter
@Setter
@NoArgsConstructor
public class LeaseAmendment {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "effective_on", nullable = false)
	private LocalDate effectiveOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private AmendmentKind kind;

	@Column(name = "rent_amount", precision = 19, scale = 4)
	private BigDecimal rentAmount;

	@Column(name = "maintenance_charge", precision = 19, scale = 4)
	private BigDecimal maintenanceCharge;

	@Column(name = "end_on")
	private LocalDate endOn;

	@Column(name = "due_day")
	private Integer dueDay;

	@Column(name = "notice_days")
	private Integer noticeDays;

	@Column(nullable = false, length = 500)
	private String reason;

	@Column(nullable = false, length = 4000)
	private String changes;

	@Column(name = "approved_by")
	private UUID approvedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
