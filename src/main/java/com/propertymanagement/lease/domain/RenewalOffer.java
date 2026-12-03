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

@Entity
@Table(name = "renewal_offer")
@Getter
@Setter
@NoArgsConstructor
public class RenewalOffer {

	@Id
	private UUID id;

	@Column(name = "lease_id", nullable = false)
	private UUID leaseId;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on", nullable = false)
	private LocalDate endOn;

	@Column(name = "rent_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal rentAmount;

	@Column(name = "maintenance_charge", nullable = false, precision = 19, scale = 4)
	private BigDecimal maintenanceCharge = BigDecimal.ZERO;

	@Column(name = "deposit_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal depositAmount = BigDecimal.ZERO;

	@Column(name = "respond_by", nullable = false)
	private LocalDate respondBy;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private RenewalStatus status;

	@Column(length = 500)
	private String note;

	@Column(name = "responded_at")
	private Instant respondedAt;

	@Column(name = "responded_by")
	private UUID respondedBy;

	@Column(name = "successor_lease_id")
	private UUID successorLeaseId;

	@Column(name = "created_by")
	private UUID createdBy;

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
			status = RenewalStatus.OFFERED;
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
