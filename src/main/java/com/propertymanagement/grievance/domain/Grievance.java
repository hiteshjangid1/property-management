package com.propertymanagement.grievance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A complaint or DPDP data-principal request raised by any signed-in user. Staff triage and
 * resolve it; the record is never deleted so the redressal trail survives.
 */
@Entity
@Table(name = "grievance")
@Getter
@Setter
@NoArgsConstructor
public class Grievance {

	@Id
	private UUID id;

	@Column(nullable = false, length = 30)
	private String reference;

	@Column(name = "property_id")
	private UUID propertyId;

	@Column(name = "raised_by_user_id", nullable = false)
	private UUID raisedByUserId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private GrievanceCategory category;

	@Column(nullable = false, length = 200)
	private String subject;

	@Column(nullable = false, length = 4000)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private GrievanceStatus status;

	@Column(name = "assigned_to_user_id")
	private UUID assignedToUserId;

	@Column(name = "resolution_note", length = 4000)
	private String resolutionNote;

	@Column(name = "due_on")
	private LocalDate dueOn;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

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
		if (status == null) {
			status = GrievanceStatus.OPEN;
		}
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public boolean isOverdue(LocalDate on) {
		return status != null && status.isOpen() && dueOn != null && dueOn.isBefore(on);
	}
}
