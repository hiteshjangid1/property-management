package com.propertymanagement.maintenance.domain;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_order")
@Getter
@Setter
@NoArgsConstructor
public class WorkOrder {

	@Id
	private UUID id;

	@Column(name = "property_id", nullable = false)
	private UUID propertyId;

	@Column(name = "unit_id")
	private UUID unitId;

	@Column(name = "lease_id")
	private UUID leaseId;

	@Column(name = "work_order_no", nullable = false, length = 40)
	private String workOrderNo;

	@Column(name = "raised_by_user_id")
	private UUID raisedByUserId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private WorkOrderCategory category;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(length = 4000)
	private String description;

	@Column(name = "access_instructions", length = 1000)
	private String accessInstructions;

	@Column(name = "permission_to_enter", nullable = false)
	private boolean permissionToEnter;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private WorkOrderPriority priority;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private WorkOrderStatus status;

	@Column(name = "sla_due_at", nullable = false)
	private Instant slaDueAt;

	@Column(name = "assigned_user_id")
	private UUID assignedUserId;

	@Column(name = "vendor_name", length = 255)
	private String vendorName;

	@Column(name = "vendor_id")
	private UUID vendorId;

	@Column(name = "scheduled_for")
	private Instant scheduledFor;

	@Column(name = "labour_cost", precision = 19, scale = 4)
	private BigDecimal labourCost;

	@Column(name = "materials_cost", precision = 19, scale = 4)
	private BigDecimal materialsCost;

	@Enumerated(EnumType.STRING)
	@Column(name = "billable_to", length = 20)
	private BillableTo billableTo;

	@Column(name = "escalation_level", nullable = false)
	private int escalationLevel;

	@Column(name = "completed_at")
	private Instant completedAt;

	@Column(name = "closed_at")
	private Instant closedAt;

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
			status = WorkOrderStatus.NEW;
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

	public boolean isSlaBreached(Instant now) {
		return status.isOpen() && slaDueAt != null && now.isAfter(slaDueAt);
	}
}
