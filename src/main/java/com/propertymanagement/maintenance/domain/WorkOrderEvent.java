package com.propertymanagement.maintenance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_order_event")
@Getter
@Setter
@NoArgsConstructor
public class WorkOrderEvent {

	@Id
	private UUID id;

	@Column(name = "work_order_id", nullable = false)
	private UUID workOrderId;

	@Column(nullable = false, length = 30)
	private String kind;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", length = 20)
	private WorkOrderStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", length = 20)
	private WorkOrderStatus toStatus;

	@Column(length = 2000)
	private String note;

	@Column(name = "actor_user_id")
	private UUID actorUserId;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (occurredAt == null) {
			occurredAt = Instant.now();
		}
	}
}
