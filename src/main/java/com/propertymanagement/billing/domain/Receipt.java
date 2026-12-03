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
import java.util.UUID;

/**
 * Money received against a lease. {@code unappliedAmount} is the tenant's credit: an overpayment
 * or advance that is applied to the next open invoice. Receipts are never edited after the fact;
 * a bounce or reversal unwinds the allocations and stamps the receipt.
 */
@Entity
@Table(name = "receipt")
@Getter
@Setter
@NoArgsConstructor
public class Receipt {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "receipt_no", nullable = false, length = 40)
	private String receiptNo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentMethod method;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReceiptStatus status;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Column(name = "unapplied_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal unappliedAmount = BigDecimal.ZERO;

	@Column(name = "received_on", nullable = false)
	private LocalDate receivedOn;

	@Column(length = 100)
	private String reference;

	@Column(name = "gateway_reference", length = 100)
	private String gatewayReference;

	@Column(name = "idempotency_key", length = 100)
	private String idempotencyKey;

	@Column(name = "proof_document_id")
	private UUID proofDocumentId;

	@Column(name = "reversal_reason", length = 500)
	private String reversalReason;

	@Column(name = "reversed_at")
	private Instant reversedAt;

	@Column(name = "recorded_by")
	private UUID recordedBy;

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
			status = ReceiptStatus.CLEARED;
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
