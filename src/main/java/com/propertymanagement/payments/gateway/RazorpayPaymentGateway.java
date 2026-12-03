package com.propertymanagement.payments.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Razorpay adapter behind the {@link PaymentGateway} port. It is only created when
 * {@code app.gateway.provider=razorpay}; the dummy adapter remains the default so tests and
 * local development never touch a live gateway.
 */
@Component
@ConditionalOnProperty(prefix = "app.gateway", name = "provider", havingValue = "razorpay")
public class RazorpayPaymentGateway implements PaymentGateway {

	private final GatewayProperties properties;
	private final ObjectMapper objectMapper;
	private final RestClient restClient;

	public RazorpayPaymentGateway(GatewayProperties properties, ObjectMapper objectMapper) {
		this.properties = properties;
		this.objectMapper = objectMapper;
		this.restClient = RestClient.builder()
				.baseUrl(properties.getBaseUrl())
				.defaultHeaders(headers -> headers.setBasicAuth(properties.getKeyId(),
						properties.getKeySecret()))
				.build();
	}

	@Override
	public PaymentIntent createPayment(PaymentRequest request) {
		requirePositive(request.amount());
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("amount", toPaise(request.amount()));
		body.put("currency", request.currency() == null ? "INR" : request.currency());
		body.put("receipt", request.invoiceId() == null ? UUID.randomUUID().toString()
				: request.invoiceId().toString());
		body.put("notes", Map.of("description", request.description() == null ? "" : request.description()));
		String response = restClient.post()
				.uri("/v1/orders")
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(String.class);
		JsonNode node = read(response);
		return new PaymentIntent(text(node, "id"), request.invoiceId(), request.amount(),
				text(node, "currency"), status(text(node, "status")), Instant.now());
	}

	@Override
	public Optional<PaymentIntent> findPayment(String gatewayReference) {
		if (gatewayReference == null || gatewayReference.isBlank()) {
			return Optional.empty();
		}
		try {
			String response = restClient.get()
					.uri("/v1/payments/{id}", gatewayReference)
					.retrieve()
					.body(String.class);
			JsonNode node = read(response);
			BigDecimal amount = new BigDecimal(node.path("amount").asLong(0))
					.divide(BigDecimal.valueOf(100));
			return Optional.of(new PaymentIntent(text(node, "id"), null, amount,
					text(node, "currency"), status(text(node, "status")), Instant.now()));
		} catch (RuntimeException ex) {
			return Optional.empty();
		}
	}

	@Override
	public RefundResult refund(RefundRequest request) {
		if (request == null || request.gatewayReference() == null) {
			return new RefundResult(null, null, RefundStatus.FAILED, null, "UNKNOWN_PAYMENT");
		}
		requirePositive(request.amount());
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("amount", toPaise(request.amount()));
		body.put("notes", Map.of("reason", request.reason() == null ? "" : request.reason()));
		try {
			String response = restClient.post()
					.uri("/v1/payments/{id}/refund", request.gatewayReference())
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(String.class);
			JsonNode node = read(response);
			String status = text(node, "status");
			boolean ok = "processed".equalsIgnoreCase(status) || "pending".equalsIgnoreCase(status);
			return new RefundResult(request.gatewayReference(), text(node, "id"),
					ok ? RefundStatus.SUCCEEDED : RefundStatus.FAILED, request.amount(),
					ok ? null : status);
		} catch (RuntimeException ex) {
			return new RefundResult(request.gatewayReference(), null, RefundStatus.FAILED,
					request.amount(), ex.getMessage());
		}
	}

	private JsonNode read(String response) {
		try {
			return objectMapper.readTree(response);
		} catch (RuntimeException ex) {
			throw new IllegalStateException("The gateway returned an unreadable response", ex);
		}
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node == null ? null : node.get(field);
		return value == null || value.isNull() ? null : value.asText();
	}

	private static PaymentStatus status(String gatewayStatus) {
		if (gatewayStatus == null) {
			return PaymentStatus.PENDING;
		}
		return switch (gatewayStatus.toLowerCase()) {
			case "paid", "captured", "authorized" -> PaymentStatus.SUCCEEDED;
			case "failed" -> PaymentStatus.FAILED;
			case "refunded" -> PaymentStatus.REFUNDED;
			default -> PaymentStatus.PENDING;
		};
	}

	private static long toPaise(BigDecimal amount) {
		return amount.multiply(BigDecimal.valueOf(100)).longValueExact();
	}

	private static void requirePositive(BigDecimal amount) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
	}
}
