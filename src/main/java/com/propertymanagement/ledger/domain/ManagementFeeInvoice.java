package com.propertymanagement.ledger.domain;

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

/** A management-fee invoice raised on a property owner, including GST and TDS captured on payment. */
@Entity
@Table(name = "management_fee_invoice")
@Getter
@Setter
@NoArgsConstructor
public class ManagementFeeInvoice {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "owner_id")
	private UUID ownerId;

	@Column(name = "invoice_no", nullable = false, length = 40)
	private String invoiceNo;

	@Column(name = "period_label", nullable = false, length = 7)
	private String periodLabel;

	@Column(name = "base_fee", nullable = false, precision = 19, scale = 4)
	private BigDecimal baseFee;

	@Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
	private BigDecimal gstRate;

	@Column(name = "gst_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal gstAmount;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal total;

	@Column(name = "tds_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal tdsAmount = BigDecimal.ZERO;

	@Column(name = "paid_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal paidAmount = BigDecimal.ZERO;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ManagementFeeStatus status;

	@Column(name = "issued_on", nullable = false)
	private LocalDate issuedOn;

	@Column(name = "due_on", nullable = false)
	private LocalDate dueOn;

	@Column(name = "paid_on")
	private LocalDate paidOn;

	@Column(length = 100)
	private String reference;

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
			status = ManagementFeeStatus.ISSUED;
		}
		if (tdsAmount == null) {
			tdsAmount = BigDecimal.ZERO;
		}
		if (paidAmount == null) {
			paidAmount = BigDecimal.ZERO;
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

	public BigDecimal balance() {
		return total.subtract(paidAmount);
	}

	public void refreshStatus() {
		if (paidAmount.signum() <= 0) {
			status = ManagementFeeStatus.ISSUED;
		} else if (paidAmount.compareTo(total) >= 0) {
			status = ManagementFeeStatus.PAID;
		} else {
			status = ManagementFeeStatus.PARTIALLY_PAID;
		}
	}
}
