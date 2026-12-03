package com.propertymanagement.payments.gateway;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.payments.web.dto.GatewayDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Verifies and records payment-gateway webhooks. Signature verification is constant-time and
 * fails closed when no webhook secret is configured. Duplicate deliveries are idempotent.
 */
@Service
public class GatewayWebhookService {

	private final GatewayWebhookEventRepository repository;
	private final GatewayProperties properties;
	private final ObjectMapper objectMapper;
	private final AuditService auditService;

	public GatewayWebhookService(GatewayWebhookEventRepository repository, GatewayProperties properties,
			ObjectMapper objectMapper, AuditService auditService) {
		this.repository = repository;
		this.properties = properties;
		this.objectMapper = objectMapper;
		this.auditService = auditService;
	}

	@Transactional
	public GatewayWebhookEvent handle(String provider, String rawBody, String signature, String eventId) {
		if (provider == null || !provider.equalsIgnoreCase("razorpay")) {
			throw ApiException.badRequest("UNSUPPORTED_GATEWAY", "Unknown gateway provider");
		}
		verifySignature(rawBody, signature);
		JsonNode body = parse(rawBody);
		String eventType = body.path("event").asText("unknown");
		String reference = paymentReference(body);
		String dedupe = eventId != null && !eventId.isBlank() ? eventId : reference;
		if (dedupe != null) {
			var existing = repository
					.findFirstByProviderAndGatewayReferenceAndEventTypeOrderByReceivedAtDesc(
							provider.toLowerCase(), reference, eventType);
			if (existing.isPresent() && existing.get().getSignature() != null
					&& existing.get().getSignature().equals(signature)) {
				return existing.get();
			}
		}
		GatewayWebhookEvent event = new GatewayWebhookEvent();
		event.setProvider(provider.toLowerCase());
		event.setEventType(eventType);
		event.setGatewayReference(reference);
		event.setSignature(signature);
		event.setPayload(rawBody == null ? null : truncate(rawBody, 8000));
		event.setStatus(GatewayWebhookStatus.RECEIVED);
		repository.save(event);
		auditService.record("gateway.webhook_received", "GatewayWebhookEvent", event.getId(), null,
				Map.of("provider", event.getProvider(), "eventType", eventType,
						"reference", reference == null ? "" : reference));
		return event;
	}

	@Transactional(readOnly = true)
	public List<GatewayWebhookEvent> list(GatewayWebhookStatus status) {
		return status == null ? repository.findAllByOrderByReceivedAtDesc()
				: repository.findAllByStatusOrderByReceivedAtDesc(status);
	}

	@Transactional
	public GatewayWebhookEvent reconcile(UUID id, String note) {
		GatewayWebhookEvent event = repository.findById(id)
				.orElseThrow(() -> ApiException.notFound("GATEWAY_EVENT_NOT_FOUND",
						"Gateway event not found"));
		if (event.getStatus() == GatewayWebhookStatus.RECONCILED) {
			return event;
		}
		event.setStatus(GatewayWebhookStatus.RECONCILED);
		event.setReconciledAt(Instant.now());
		event.setNote(note);
		repository.save(event);
		auditService.record("gateway.webhook_reconciled", "GatewayWebhookEvent", event.getId(), null,
				Map.of("note", note == null ? "" : note));
		return event;
	}

	public void verifySignature(String rawBody, String signature) {
		String secret = properties.getWebhookSecret();
		if (secret == null || secret.isBlank()) {
			throw ApiException.badRequest("WEBHOOK_SECRET_MISSING",
					"Configure app.gateway.webhook-secret before accepting gateway callbacks");
		}
		if (signature == null || signature.isBlank() || rawBody == null) {
			throw ApiException.badRequest("INVALID_WEBHOOK_SIGNATURE", "Missing webhook signature");
		}
		String expected = hmacHex(secret, rawBody);
		boolean valid = MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
				signature.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII));
		if (!valid) {
			throw ApiException.badRequest("INVALID_WEBHOOK_SIGNATURE", "The webhook signature is invalid");
		}
	}

	static String hmacHex(String secret, String body) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception ex) {
			throw new IllegalStateException("HMAC is unavailable", ex);
		}
	}

	private JsonNode parse(String rawBody) {
		try {
			return objectMapper.readTree(rawBody == null ? "{}" : rawBody);
		} catch (RuntimeException ex) {
			throw ApiException.badRequest("INVALID_WEBHOOK_PAYLOAD", "The webhook payload is malformed");
		}
	}

	private static String paymentReference(JsonNode body) {
		JsonNode payload = body.path("payload");
		JsonNode payment = payload.path("payment").path("entity").path("id");
		if (!payment.isMissingNode() && !payment.isNull()) {
			return payment.asText();
		}
		JsonNode refund = payload.path("refund").path("entity").path("payment_id");
		if (!refund.isMissingNode() && !refund.isNull()) {
			return refund.asText();
		}
		return null;
	}

	private static String truncate(String value, int max) {
		return value.length() <= max ? value : value.substring(0, max);
	}
}
