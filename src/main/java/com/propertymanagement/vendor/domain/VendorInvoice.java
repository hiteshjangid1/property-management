package com.propertymanagement.vendor.domain;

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

@Entity
@Table(name = "vendor_invoice")
@Getter
@Setter
@NoArgsConstructor
public class VendorInvoice {

	@Id
	private UUID id;

	@Column(name = "vendor_id", nullable = false)
	private UUID vendorId;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "work_order_id")
	private UUID workOrderId;

	@Column(name = "invoice_no", nullable = false, length = 60)
	private String invoiceNo;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Column(name = "gst_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal gstAmount = BigDecimal.ZERO;

	@Column(name = "tds_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal tdsAmount = BigDecimal.ZERO;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private VendorInvoiceStatus status;

	@Column(name = "invoice_date", nullable = false)
	private LocalDate invoiceDate;

	@Column(name = "due_on")
	private LocalDate dueOn;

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
			status = VendorInvoiceStatus.RECEIVED;
		}
		if (gstAmount == null) {
			gstAmount = BigDecimal.ZERO;
		}
		if (tdsAmount == null) {
			tdsAmount = BigDecimal.ZERO;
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

	/** Cash payable to the vendor: gross less TDS withheld. GST is payable to the vendor but
	 *  claimable as input credit, so it is posted to a separate GST input account. */
	public BigDecimal payableAmount() {
		return amount.add(gstAmount).subtract(tdsAmount);
	}
}
