package com.propertymanagement.audit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_event")
@Getter
@Setter
@NoArgsConstructor
public class AuditEvent {

	@Id
	private UUID id;

	@Column(name = "event_seq", nullable = false, unique = true)
	private long eventSeq;

	@Column(name = "actor_user_id")
	private UUID actorUserId;

	@Column(name = "actor_email", length = 255)
	private String actorEmail;

	@Column(nullable = false, length = 100)
	private String action;

	@Column(name = "entity_type", nullable = false, length = 100)
	private String entityType;

	@Column(name = "entity_id")
	private UUID entityId;

	@Column(name = "before_state", length = 4000)
	private String beforeState;

	@Column(name = "after_state", length = 4000)
	private String afterState;

	@Column(name = "request_id", length = 64)
	private String requestId;

	@Column(length = 64)
	private String ip;

	@Column(name = "prev_hash", length = 64)
	private String prevHash;

	@Column(nullable = false, length = 64)
	private String hash;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;
}
