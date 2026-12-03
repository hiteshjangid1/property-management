package com.propertymanagement.payments.web.dto;

import com.propertymanagement.payments.gateway.GatewayWebhookEvent;
import com.propertymanagement.payments.gateway.GatewayWebhookStatus;

import java.time.Instant;
import java.util.UUID;

public final class GatewayDtos {

	private GatewayDtos() {
	}

	public record WebhookResponse(UUID id, String provider, String eventType, String gatewayReference,
			GatewayWebhookStatus status, Instant receivedAt) {

		public static WebhookResponse from(GatewayWebhookEvent event) {
			return new WebhookResponse(event.getId(), event.getProvider(), event.getEventType(),
					event.getGatewayReference(), event.getStatus(), event.getReceivedAt());
		}
	}

	public record EventResponse(UUID id, String provider, String eventType, String gatewayReference,
			GatewayWebhookStatus status, String note, Instant receivedAt, Instant reconciledAt) {

		public static EventResponse from(GatewayWebhookEvent event) {
			return new EventResponse(event.getId(), event.getProvider(), event.getEventType(),
					event.getGatewayReference(), event.getStatus(), event.getNote(),
					event.getReceivedAt(), event.getReconciledAt());
		}
	}

	public record ReconcileRequest(String note) {
	}
}
