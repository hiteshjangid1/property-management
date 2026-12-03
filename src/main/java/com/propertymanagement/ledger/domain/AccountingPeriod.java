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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A month or financial year that can be locked once its books are closed. */
@Entity
@Table(name = "accounting_period")
@Getter
@Setter
@NoArgsConstructor
public class AccountingPeriod {

	@Id
	private UUID id;

	@Column(nullable = false, length = 60)
	private String label;

	@Column(name = "start_on", nullable = false)
	private LocalDate startOn;

	@Column(name = "end_on", nullable = false)
	private LocalDate endOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AccountingPeriodStatus status;

	@Column(name = "closed_by")
	private UUID closedBy;

	@Column(name = "closed_at")
	private Instant closedAt;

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
			status = AccountingPeriodStatus.OPEN;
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

	public boolean contains(LocalDate date) {
		return !date.isBefore(startOn) && !date.isAfter(endOn);
	}
}
