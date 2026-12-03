package com.propertymanagement.portfolio.web.dto;

import com.propertymanagement.portfolio.domain.Building;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class BuildingDtos {

	private BuildingDtos() {
	}

	public record BuildingRequest(
			@NotBlank @Size(max = 255) String name,
			@Min(0) Integer floors,
			@Min(1800) @Max(2200) Integer yearBuilt) {
	}

	public record BuildingResponse(UUID id, UUID propertyId, String name, Integer floors, Integer yearBuilt,
			Instant createdAt) {

		public static BuildingResponse from(Building building) {
			return new BuildingResponse(
					building.getId(),
					building.getPropertyId(),
					building.getName(),
					building.getFloors(),
					building.getYearBuilt(),
					building.getCreatedAt());
		}
	}
}
