package com.propertymanagement.billing.domain;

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
import java.util.UUID;

@Entity
@Table(name = "invoice_line")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceLine {

	@Id
	private UUID id;

	@Column(name = "invoice_id", nullable = false)
	private UUID invoiceId;

	@Enumerated(EnumType.STRING)
	@Column(name = "charge_type", nullable = false, length = 30)
	private ChargeType chargeType;

	@Column(nullable = false, length = 500)
	private String description;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Column(name = "waived_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal waivedAmount = BigDecimal.ZERO;

	@Column(name = "waiver_reason", length = 500)
	private String waiverReason;

	@Column(name = "waived_by")
	private UUID waivedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public static InvoiceLine of(ChargeType type, String description, BigDecimal amount) {
		InvoiceLine line = new InvoiceLine();
		line.setChargeType(type);
		line.setDescription(description);
		line.setAmount(Money.round(amount));
		return line;
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (waivedAmount == null) {
			waivedAmount = BigDecimal.ZERO;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public BigDecimal netAmount() {
		return amount.subtract(waivedAmount == null ? BigDecimal.ZERO : waivedAmount);
	}
}
