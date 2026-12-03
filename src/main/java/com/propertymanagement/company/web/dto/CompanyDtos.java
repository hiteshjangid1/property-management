package com.propertymanagement.company.web.dto;

import com.propertymanagement.company.domain.Company;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class CompanyDtos {

	private CompanyDtos() {
	}

	public record CompanyRequest(
			@NotBlank @Size(max = 255) String legalName,
			@Size(max = 20) String gstin,
			@Size(max = 10) String pan,
			@Size(max = 500) String address,
			@Size(max = 100) String state,
			@Size(max = 20) String phone,
			@Size(max = 255) String email,
			@Min(1) @Max(12) Integer fyStartMonth,
			@Size(max = 60) String timezone,
			@Size(max = 3) String currency,
			@Size(max = 4000) String bankAccounts,
			@Size(max = 255) String signatoryName,
			@Size(max = 100) String signatoryDesignation) {
	}

	public record CompanyResponse(UUID id, String legalName, String gstin, String panMasked, String address,
			String state, String phone, String email, String logoKey, int fyStartMonth, String timezone,
			String currency, String bankAccounts, String signatoryName, String signatoryDesignation,
			Instant updatedAt) {

		public static CompanyResponse from(Company company) {
			return new CompanyResponse(
					company.getId(),
					company.getLegalName(),
					company.getGstin(),
					maskPan(company.getPanEnc()),
					company.getAddress(),
					company.getState(),
					company.getPhone(),
					company.getEmail(),
					company.getLogoKey(),
					company.getFyStartMonth(),
					company.getTimezone(),
					company.getCurrency(),
					company.getBankAccounts(),
					company.getSignatoryName(),
					company.getSignatoryDesignation(),
					company.getUpdatedAt());
		}

		private static String maskPan(String pan) {
			if (pan == null || pan.isBlank()) {
				return null;
			}
			if (pan.length() <= 4) {
				return "XXXXX";
			}
			return "XXXXX" + pan.substring(5);
		}
	}
}
