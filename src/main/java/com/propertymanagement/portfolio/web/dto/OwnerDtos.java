package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Owner;
import com.propertymanagement.portfolio.domain.OwnerEntityType;
import com.propertymanagement.portfolio.domain.OwnerStatus;
import com.propertymanagement.portfolio.service.OwnerService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class OwnerDtos {

	private OwnerDtos() {
	}

	public record OwnerRequest(
			@NotNull OwnerEntityType entityType,
			@NotBlank @Size(max = 255) String legalName,
			@Size(max = 255) String contactName,
			@Email @Size(max = 255) String email,
			@Size(max = 20) String phone,
			@Size(max = 10) String pan,
			@Size(max = 20) String gstin,
			@Size(max = 4000) String payoutDetails,
			OwnerStatus status) {
	}

	public record OwnerResponse(UUID id, OwnerEntityType entityType, String legalName, String contactName,
			String email, String phone, String panMasked, String gstin, String payoutDetails,
			OwnerStatus status, Instant createdAt) {

		public static OwnerResponse from(Owner owner) {
			return new OwnerResponse(
					owner.getId(),
					owner.getEntityType(),
					owner.getLegalName(),
					owner.getContactName(),
					owner.getEmail(),
					owner.getPhone(),
					OwnerService.maskPan(owner.getPanEnc()),
					owner.getGstin(),
					owner.getPayoutDetails(),
					owner.getStatus(),
					owner.getCreatedAt());
		}
	}
}
