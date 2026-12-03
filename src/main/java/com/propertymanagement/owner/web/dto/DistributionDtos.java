package com.propertymanagement.owner.web.dto;

import com.propertymanagement.owner.domain.DistributionStatus;
import com.propertymanagement.owner.domain.OwnerDistribution;
import com.propertymanagement.owner.domain.OwnerInvestor;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DistributionDtos {

	private DistributionDtos() {
	}

	public record InvestorRequest(
			@NotBlank @Size(max = 255) String name,
			@Email @Size(max = 255) String email,
			@Size(max = 10) String pan,
			@NotNull @DecimalMin(value = "0.0", inclusive = false) @DecimalMax("100.0") BigDecimal sharePct) {
	}

	public record InvestorResponse(UUID id, UUID ownerId, String name, String email, String pan,
			BigDecimal sharePct, Instant createdAt) {

		public static InvestorResponse from(OwnerInvestor investor) {
			return new InvestorResponse(investor.getId(), investor.getOwnerId(), investor.getName(),
					investor.getEmail(), investor.getPan(), investor.getSharePct(),
					investor.getCreatedAt());
		}
	}

	public record PayRequest(@NotNull LocalDate paidOn, @Size(max = 100) String reference) {
	}

	public record DistributionResponse(UUID id, UUID ownerId, UUID propertyId, UUID payoutId,
			UUID investorId, String investorName, BigDecimal amount, DistributionStatus status,
			LocalDate paidOn, String reference, Instant createdAt) {

		public static DistributionResponse from(OwnerDistribution distribution, String investorName) {
			return new DistributionResponse(distribution.getId(), distribution.getOwnerId(),
					distribution.getPropertyId(), distribution.getPayoutId(),
					distribution.getInvestorId(), investorName, distribution.getAmount(),
					distribution.getStatus(), distribution.getPaidOn(), distribution.getReference(),
					distribution.getCreatedAt());
		}
	}

	public record GenerateResponse(UUID payoutId, BigDecimal total, List<DistributionResponse> rows) {
	}
}
