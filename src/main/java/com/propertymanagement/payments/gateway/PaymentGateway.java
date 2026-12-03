package com.propertymanagement.payments.gateway;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Anti-corruption boundary for online payments. Phase 0 ships only the dummy adapter;
 * Phase 3 adds the real gateway and the collection flow behind this port.
 */
public interface PaymentGateway {

	/** Marker in the payment description that makes the dummy adapter decline. Ignored by real adapters. */
	String SIMULATE_FAILURE = "[simulate-failure]";

	PaymentIntent createPayment(PaymentRequest request);

	Optional<PaymentIntent> findPayment(String gatewayReference);

	RefundResult refund(RefundRequest request);

	record PaymentRequest(UUID invoiceId, BigDecimal amount, String currency, String description) {
	}

	record PaymentIntent(String gatewayReference, UUID invoiceId, BigDecimal amount, String currency,
			PaymentStatus status, Instant createdAt) {
	}

	record RefundRequest(String gatewayReference, BigDecimal amount, String reason) {
	}

	record RefundResult(String gatewayReference, String refundReference, RefundStatus status, BigDecimal amount,
			String failureReason) {
	}

	enum PaymentStatus {
		PENDING,
		SUCCEEDED,
		FAILED,
		REFUNDED
	}

	enum RefundStatus {
		SUCCEEDED,
		FAILED
	}
}
