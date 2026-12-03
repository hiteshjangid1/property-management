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
 * A residential lease. Money is not invoiced in Phase 2; the lease carries the terms that
 * Phase 3 billing and Phase 4 accounting will consume.
 */
@Entity
@Table(name = "lease")
@Getter
@Setter
@NoArgsConstructor
public class Lease {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "unit_id", nullable = false)
	private UUID unitId;

	@Enumerated(EnumType.STRING)
	@Column(name = "agreement_type", nullable = false, length = 30)
	private AgreementType agreementType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private LeaseStatus status;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on", nullable = false)
	private LocalDate endOn;

	@Column(name = "lock_in_months", nullable = false)
	private int lockInMonths;

	@Column(name = "notice_days", nullable = false)
	private int noticeDays = 30;

	@Column(name = "rent_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal rentAmount;

	@Column(name = "due_day", nullable = false)
	private int dueDay = 5;

	@Column(name = "escalation_pct", nullable = false, precision = 5, scale = 2)
	private BigDecimal escalationPct = BigDecimal.ZERO;

	@Column(name = "deposit_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal depositAmount = BigDecimal.ZERO;

	@Column(name = "deposit_months", nullable = false)
	private int depositMonths;

	@Column(name = "deposit_refund_days", nullable = false)
	private int depositRefundDays = 30;

	@Column(name = "stamp_duty", nullable = false, precision = 19, scale = 4)
	private BigDecimal stampDuty = BigDecimal.ZERO;

	@Column(name = "estamp_ref", length = 100)
	private String estampRef;

	@Column(name = "registration_no", length = 100)
	private String registrationNo;

	@Column(name = "registered_on")
	private LocalDate registeredOn;

	@Column(name = "tds_applicable", nullable = false)
	private boolean tdsApplicable;

	@Column(name = "tds_rate", precision = 5, scale = 2)
	private BigDecimal tdsRate;

	@Enumerated(EnumType.STRING)
	@Column(name = "tds_deductor", nullable = false, length = 20)
	private TdsDeductor tdsDeductor = TdsDeductor.TENANT;

	@Column(name = "maintenance_charge", nullable = false, precision = 19, scale = 4)
	private BigDecimal maintenanceCharge = BigDecimal.ZERO;

	@Column(name = "maintenance_included", nullable = false)
	private boolean maintenanceIncluded;

	@Enumerated(EnumType.STRING)
	@Column(name = "proration_rule", nullable = false, length = 30)
	private ProrationRule prorationRule = ProrationRule.ACTUAL_DAYS;

	@Column(name = "late_fee_flat", nullable = false, precision = 19, scale = 4)
	private BigDecimal lateFeeFlat = BigDecimal.ZERO;

	@Column(name = "late_fee_pct", nullable = false, precision = 5, scale = 2)
	private BigDecimal lateFeePct = BigDecimal.ZERO;

	@Column(name = "grace_days", nullable = false)
	private int graceDays = 3;

	@Column(name = "kyc_waiver_reason", length = 500)
	private String kycWaiverReason;

	@Column(name = "signed_at")
	private Instant signedAt;

	@Column(name = "terminated_at")
	private Instant terminatedAt;

	@Column(name = "terminated_reason", length = 500)
	private String terminatedReason;

	@Column(name = "previous_lease_id")
	private UUID previousLeaseId;

	@Column(name = "sent_for_signature_at")
	private Instant sentForSignatureAt;

	@Column(name = "moved_out_on")
	private LocalDate movedOutOn;

	@Column(name = "move_out_notes", length = 2000)
	private String moveOutNotes;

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
			status = LeaseStatus.DRAFT;
		}
		if (tdsDeductor == null) {
			tdsDeductor = TdsDeductor.TENANT;
		}
		if (prorationRule == null) {
			prorationRule = ProrationRule.ACTUAL_DAYS;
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

	public boolean isEditable() {
		return status == LeaseStatus.DRAFT || status == LeaseStatus.PENDING_SIGNATURE;
	}

	/**
	 * Last day that can be billed. A month-to-month tenancy runs until move-out, so its original
	 * end date no longer limits billing.
	 */
	public LocalDate billingEnd() {
		if (movedOutOn != null) {
			return movedOutOn;
		}
		return status == LeaseStatus.MONTH_TO_MONTH ? LocalDate.of(9999, 12, 31) : endOn;
	}

	public boolean isOccupying() {
		return status == LeaseStatus.ACTIVE || status == LeaseStatus.RENEWAL_OFFERED
				|| status == LeaseStatus.MONTH_TO_MONTH || status == LeaseStatus.NOTICE_GIVEN;
	}
}
