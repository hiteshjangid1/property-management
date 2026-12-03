package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Ownership;
import com.propertymanagement.portfolio.service.OwnershipService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class OwnershipDtos {

	private OwnershipDtos() {
	}

	public record OwnershipRequest(
			@NotNull UUID ownerId,
			UUID unitId,
			@NotNull @DecimalMin("0.0001") @DecimalMax("100") BigDecimal sharePct,
			@NotNull LocalDate effectiveFrom,
			LocalDate effectiveTo) {
	}

	public record OwnershipResponse(UUID id, UUID ownerId, String ownerName, UUID propertyId, UUID unitId,
			BigDecimal sharePct, LocalDate effectiveFrom, LocalDate effectiveTo, Instant createdAt) {

		public static OwnershipResponse from(OwnershipService.OwnershipView view) {
			Ownership ownership = view.ownership();
			return new OwnershipResponse(
					ownership.getId(),
					ownership.getOwnerId(),
					view.ownerName(),
					ownership.getPropertyId(),
					ownership.getUnitId(),
					ownership.getSharePct(),
					ownership.getEffectiveFrom(),
					ownership.getEffectiveTo(),
					ownership.getCreatedAt());
		}
	}

	public record OwnershipSummaryResponse(LocalDate onDate, BigDecimal totalSharePct, boolean balanced,
			int shares) {

		public static OwnershipSummaryResponse from(OwnershipService.OwnershipSummary summary) {
			return new OwnershipSummaryResponse(summary.onDate(), summary.totalSharePct(), summary.balanced(),
					summary.shares());
		}
	}
}
