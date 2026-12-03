package com.propertymanagement.billing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

@Entity
@Table(name = "invoice")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "unit_id", nullable = false)
	private UUID unitId;

	@Column(name = "invoice_no", nullable = false, length = 40)
	private String invoiceNo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InvoiceKind kind;

	@Column(name = "run_key", length = 80)
	private String runKey;

	@Column(name = "period_start")
	private LocalDate periodStart;

	@Column(name = "period_end")
	private LocalDate periodEnd;

	@Column(name = "issued_on", nullable = false)
	private LocalDate issuedOn;

	@Column(name = "due_on", nullable = false)
	private LocalDate dueOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InvoiceStatus status;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal total = BigDecimal.ZERO;

	@Column(name = "amount_paid", nullable = false, precision = 19, scale = 4)
	private BigDecimal amountPaid = BigDecimal.ZERO;

	@Column(name = "void_reason", length = 500)
	private String voidReason;

	@Version
	private Long version;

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
			status = InvoiceStatus.OPEN;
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
		if (status == InvoiceStatus.VOID) {
			return BigDecimal.ZERO;
		}
		return total.subtract(amountPaid);
	}

	public boolean isCollectible() {
		return status == InvoiceStatus.OPEN || status == InvoiceStatus.PARTIALLY_PAID;
	}

	public void recalculate(Collection<InvoiceLine> lines) {
		total = Money.round(lines.stream()
				.map(InvoiceLine::netAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add));
		refreshStatus();
	}

	public void applyPayment(BigDecimal amount) {
		if (amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment must be positive");
		}
		if (amount.compareTo(balance()) > 0) {
			throw new IllegalStateException("Payment exceeds the invoice balance");
		}
		amountPaid = amountPaid.add(amount);
		refreshStatus();
	}

	public void reversePayment(BigDecimal amount) {
		amountPaid = amountPaid.subtract(amount).max(BigDecimal.ZERO);
		refreshStatus();
	}

	public void refreshStatus() {
		if (status == InvoiceStatus.VOID) {
			return;
		}
		if (amountPaid.signum() == 0) {
			status = total.signum() == 0 ? InvoiceStatus.PAID : InvoiceStatus.OPEN;
		} else if (amountPaid.compareTo(total) >= 0) {
			status = InvoiceStatus.PAID;
		} else {
			status = InvoiceStatus.PARTIALLY_PAID;
		}
	}
}
