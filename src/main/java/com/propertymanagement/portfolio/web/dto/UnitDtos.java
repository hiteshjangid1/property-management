package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Furnishing;
import com.propertymanagement.portfolio.domain.Unit;
import com.propertymanagement.portfolio.domain.UnitStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class UnitDtos {

	private UnitDtos() {
	}

	public record UnitRequest(
			@NotBlank @Size(max = 100) String label,
			UUID buildingId,
			@Min(0) Integer beds,
			@DecimalMin("0") BigDecimal baths,
			@Min(1) Integer sqft,
			@NotNull @DecimalMin("0.01") BigDecimal marketRent,
			UnitStatus status,
			Furnishing furnishing) {
	}

	public record UnitStatusRequest(@NotNull UnitStatus status) {
	}

	public record UnitResponse(UUID id, UUID propertyId, UUID buildingId, String label, int beds,
			BigDecimal baths, Integer sqft, BigDecimal marketRent, UnitStatus status, Furnishing furnishing,
			Instant createdAt) {

		public static UnitResponse from(Unit unit) {
			return new UnitResponse(
					unit.getId(),
					unit.getPropertyId(),
					unit.getBuildingId(),
					unit.getLabel(),
					unit.getBeds(),
					unit.getBaths(),
					unit.getSqft(),
					unit.getMarketRent(),
					unit.getStatus(),
					unit.getFurnishing(),
					unit.getCreatedAt());
		}
	}
}
