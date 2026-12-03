package com.propertymanagement.payments.gateway;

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

/** A signed callback from the payment gateway, kept for daily reconciliation. */
@Entity
@Table(name = "gateway_webhook_event")
@Getter
@Setter
@NoArgsConstructor
public class GatewayWebhookEvent {

	@Id
	private UUID id;

	@Column(nullable = false, length = 30)
	private String provider;

	@Column(name = "event_type", nullable = false, length = 60)
	private String eventType;

	@Column(name = "gateway_reference", length = 120)
	private String gatewayReference;

	@Column(length = 255)
	private String signature;

	@Column(length = 8000)
	private String payload;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private GatewayWebhookStatus status;

	@Column(length = 1000)
	private String note;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	@Column(name = "reconciled_at")
	private Instant reconciledAt;

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (status == null) {
			status = GatewayWebhookStatus.RECEIVED;
		}
		if (receivedAt == null) {
			receivedAt = Instant.now();
		}
	}
}
