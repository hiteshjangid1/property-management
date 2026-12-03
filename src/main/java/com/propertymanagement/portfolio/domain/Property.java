package com.propertymanagement.portfolio.domain;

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
import java.util.UUID;

@Entity
@Table(name = "property")
@Getter
@Setter
@NoArgsConstructor
public class Property {

	@Id
	private UUID id;

	@Column(nullable = false, length = 255)
	private String name;

	@Column(name = "address_line1", nullable = false, length = 500)
	private String addressLine1;

	@Column(length = 255)
	private String locality;

	@Column(nullable = false, length = 100)
	private String city;

	@Column(nullable = false, length = 100)
	private String state;

	@Column(name = "pin_code", nullable = false, length = 10)
	private String pinCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "property_type", nullable = false, length = 30)
	private PropertyType propertyType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PropertyStatus status;

	@Column(name = "default_deposit_months", nullable = false)
	private int defaultDepositMonths;

	@Column(name = "default_due_day", nullable = false)
	private int defaultDueDay;

	@Column(name = "grace_days", nullable = false)
	private int graceDays;

	@Column(name = "approval_threshold", nullable = false, precision = 19, scale = 4)
	private BigDecimal approvalThreshold;

	@Column(name = "late_fee_flat", nullable = false, precision = 19, scale = 4)
	private BigDecimal lateFeeFlat = BigDecimal.ZERO;

	@Column(name = "late_fee_pct", nullable = false, precision = 5, scale = 2)
	private BigDecimal lateFeePct = BigDecimal.ZERO;

	@Column(name = "notice_days", nullable = false)
	private int noticeDays = 30;

	@Column(length = 1000)
	private String amenities;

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
		if (status == null) {
			status = PropertyStatus.ACTIVE;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
