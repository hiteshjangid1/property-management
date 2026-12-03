package com.propertymanagement.owner.domain;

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

/** A share of an owner payout allocated to one investor in a multi-investor entity. */
@Entity
@Table(name = "owner_distribution")
@Getter
@Setter
@NoArgsConstructor
public class OwnerDistribution {

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "payout_id")
	private UUID payoutId;

	@Column(name = "investor_id", nullable = false)
	private UUID investorId;

	@Column(nullable = false, precision = 19, scale = 4)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DistributionStatus status;

	@Column(name = "paid_on")
	private LocalDate paidOn;

	@Column(length = 100)
	private String reference;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = DistributionStatus.PENDING;
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
