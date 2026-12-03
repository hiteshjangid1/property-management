package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Property;
import com.propertymanagement.portfolio.domain.PropertyStatus;
import com.propertymanagement.portfolio.domain.PropertyType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PropertyDtos {

	private PropertyDtos() {
	}

	public record PropertyRequest(
			@NotBlank @Size(max = 255) String name,
			@NotBlank @Size(max = 500) String addressLine1,
			@Size(max = 255) String locality,
			@NotBlank @Size(max = 100) String city,
			@NotBlank @Size(max = 100) String state,
			@NotBlank @Pattern(regexp = "[1-9][0-9]{5}", message = "must be a 6 digit Indian PIN code") String pinCode,
			@NotNull PropertyType propertyType,
			@Min(0) @Max(12) Integer depositMonths,
			@Min(1) @Max(28) Integer dueDay,
			@Min(0) @Max(30) Integer graceDays,
			@DecimalMin("0") BigDecimal approvalThreshold,
			@DecimalMin("0") BigDecimal lateFeeFlat,
			@DecimalMin("0") @DecimalMax("100") BigDecimal lateFeePct,
			@Min(0) @Max(180) Integer noticeDays,
			@Size(max = 1000) String amenities) {
	}

	public record PropertyResponse(UUID id, String name, String addressLine1, String locality, String city,
			String state, String pinCode, PropertyType propertyType, PropertyStatus status,
			int depositMonths, int dueDay, int graceDays, BigDecimal approvalThreshold,
			BigDecimal lateFeeFlat, BigDecimal lateFeePct, int noticeDays, String amenities,
			Instant createdAt) {

		public static PropertyResponse from(Property property) {
			return new PropertyResponse(
					property.getId(),
					property.getName(),
					property.getAddressLine1(),
					property.getLocality(),
					property.getCity(),
					property.getState(),
					property.getPinCode(),
					property.getPropertyType(),
					property.getStatus(),
					property.getDefaultDepositMonths(),
					property.getDefaultDueDay(),
					property.getGraceDays(),
					property.getApprovalThreshold(),
					property.getLateFeeFlat(),
					property.getLateFeePct(),
					property.getNoticeDays(),
					property.getAmenities(),
					property.getCreatedAt());
		}
	}
}
