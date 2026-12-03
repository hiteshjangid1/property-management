package com.propertymanagement.vendor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_order_attachment")
@Getter
@Setter
@NoArgsConstructor
public class WorkOrderAttachment {

	@Id
	private UUID id;

	@Column(name = "work_order_id", nullable = false)
	private UUID workOrderId;

	@Column(name = "document_id", nullable = false)
	private UUID documentId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}
}
