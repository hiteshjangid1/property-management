package com.propertymanagement.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "unit", uniqueConstraints = @UniqueConstraint(
		name = "uq_unit_property_label", columnNames = {"property_id", "label"}))
@Getter
@Setter
@NoArgsConstructor
public class Unit {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "building_id")
	private UUID buildingId;

	@Column(nullable = false, length = 100)
	private String label;

	@Column(nullable = false)
	private int beds;

	@Column(nullable = false, precision = 3, scale = 1)
	private BigDecimal baths = BigDecimal.ZERO;

	private Integer sqft;

	@Column(name = "market_rent", nullable = false, precision = 19, scale = 4)
	private BigDecimal marketRent;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UnitStatus status;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private Furnishing furnishing;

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
			status = UnitStatus.VACANT;
		}
		if (furnishing == null) {
			furnishing = Furnishing.UNFURNISHED;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
