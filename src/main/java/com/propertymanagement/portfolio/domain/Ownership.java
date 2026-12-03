package com.propertymanagement.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Effective-dated share of a property (or a single unit) held by an owner.
 */
@Entity
@Table(name = "ownership")
@Getter
@Setter
@NoArgsConstructor
public class Ownership {

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "unit_id")
	private UUID unitId;

	@Column(name = "share_pct", nullable = false, precision = 7, scale = 4)
	private BigDecimal sharePct;

	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "effective_to")
	private LocalDate effectiveTo;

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
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public boolean isActiveOn(LocalDate date) {
		return !effectiveFrom.isAfter(date) && (effectiveTo == null || !effectiveTo.isBefore(date));
	}

	public boolean overlaps(LocalDate from, LocalDate to) {
		LocalDate otherEnd = to == null ? LocalDate.MAX : to;
		LocalDate thisEnd = effectiveTo == null ? LocalDate.MAX : effectiveTo;
		return !effectiveFrom.isAfter(otherEnd) && !thisEnd.isBefore(from);
	}
}
