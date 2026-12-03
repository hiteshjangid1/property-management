package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.FeeAgreement;
import com.propertymanagement.portfolio.domain.FeeType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class FeeAgreementDtos {

	private FeeAgreementDtos() {
	}

	public record FeeAgreementRequest(
			UUID ownerId,
			@NotNull FeeType feeType,
			@NotNull @DecimalMin("0") BigDecimal rate,
			@DecimalMin("0") BigDecimal minimumFee,
			@DecimalMin("0") @DecimalMax("28") BigDecimal gstRate,
			@DecimalMin("0") BigDecimal approvalThreshold,
			@NotNull LocalDate effectiveFrom,
			LocalDate effectiveTo) {
	}

	public record FeeAgreementResponse(UUID id, UUID propertyId, UUID ownerId, FeeType feeType, BigDecimal rate,
			BigDecimal minimumFee, BigDecimal gstRate, BigDecimal approvalThreshold, LocalDate effectiveFrom,
			LocalDate effectiveTo, Instant createdAt) {

		public static FeeAgreementResponse from(FeeAgreement agreement) {
			return new FeeAgreementResponse(
					agreement.getId(),
					agreement.getPropertyId(),
					agreement.getOwnerId(),
					agreement.getFeeType(),
					agreement.getRate(),
					agreement.getMinimumFee(),
					agreement.getGstRate(),
					agreement.getApprovalThreshold(),
					agreement.getEffectiveFrom(),
					agreement.getEffectiveTo(),
					agreement.getCreatedAt());
		}
	}
}
