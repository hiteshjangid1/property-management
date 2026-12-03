package com.propertymanagement.notification.domain;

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
@Table(name = "notification")
@Getter
@Setter
@NoArgsConstructor
public class Notification {

	@Id
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private NotificationEvent event;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationChannel channel;

	@Column(name = "recipient_user_id")
	private UUID recipientUserId;

	@Column(name = "recipient_address", length = 255)
	private String recipientAddress;

	@Column(nullable = false, length = 255)
	private String subject;

	@Column(nullable = false, length = 2000)
	private String body;

	@Column(name = "template_id", length = 100)
	private String templateId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationStatus status;

	@Column(length = 500)
	private String error;

	@Column(name = "related_type", length = 30)
	private String relatedType;

	@Column(name = "related_id")
	private UUID relatedId;

	@Column(name = "dedupe_key", length = 255)
	private String dedupeKey;

	@Column(name = "read_at")
	private Instant readAt;

	@Column(name = "sent_at")
	private Instant sentAt;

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
