package com.propertymanagement.grievance.web.dto;

import com.propertymanagement.grievance.domain.Grievance;
import com.propertymanagement.grievance.domain.GrievanceCategory;
import com.propertymanagement.grievance.domain.GrievanceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class GrievanceDtos {

	private GrievanceDtos() {
	}

	public record CreateRequest(
			UUID propertyId,
			@NotNull GrievanceCategory category,
			@NotBlank @Size(max = 200) String subject,
			@NotBlank @Size(max = 4000) String description) {
	}

	public record UpdateRequest(
			@NotNull GrievanceStatus status,
			UUID assignedToUserId,
			@Size(max = 4000) String resolutionNote) {
	}

	public record Response(UUID id, String reference, UUID propertyId, UUID raisedByUserId,
			GrievanceCategory category, String subject, String description, GrievanceStatus status,
			UUID assignedToUserId, String resolutionNote, LocalDate dueOn, boolean overdue,
			Instant resolvedAt, Instant createdAt, Instant updatedAt) {

		public static Response from(Grievance grievance, boolean overdue) {
			return new Response(grievance.getId(), grievance.getReference(), grievance.getPropertyId(),
					grievance.getRaisedByUserId(), grievance.getCategory(), grievance.getSubject(),
					grievance.getDescription(), grievance.getStatus(), grievance.getAssignedToUserId(),
					grievance.getResolutionNote(), grievance.getDueOn(), overdue,
					grievance.getResolvedAt(), grievance.getCreatedAt(), grievance.getUpdatedAt());
		}
	}
}
