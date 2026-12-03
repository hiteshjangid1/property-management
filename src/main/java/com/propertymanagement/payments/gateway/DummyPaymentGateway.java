package com.propertymanagement.payments.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory simulation of a payment gateway. It always approves and keeps state only for the
 * life of the process, which is exactly right for local development and demos. Never use it to
 * move real money.
 */
@Component
@ConditionalOnProperty(prefix = "app.gateway", name = "provider", havingValue = "dummy",
		matchIfMissing = true)
public class DummyPaymentGateway implements PaymentGateway {

	private final Map<String, PaymentIntent> payments = new ConcurrentHashMap<>();

	@Override
	public PaymentIntent createPayment(PaymentRequest request) {
		if (request == null || request.amount() == null || request.amount().signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		String currency = request.currency() == null || request.currency().isBlank() ? "INR" : request.currency();
		boolean fail = request.description() != null && request.description().contains(SIMULATE_FAILURE);
		PaymentIntent intent = new PaymentIntent(
				"dummy_pay_" + UUID.randomUUID(),
				request.invoiceId(),
				request.amount(),
				currency,
				fail ? PaymentStatus.FAILED : PaymentStatus.SUCCEEDED,
				Instant.now());
		payments.put(intent.gatewayReference(), intent);
		return intent;
	}

	@Override
	public Optional<PaymentIntent> findPayment(String gatewayReference) {
		return Optional.ofNullable(gatewayReference).map(payments::get);
	}

	@Override
	public RefundResult refund(RefundRequest request) {
		PaymentIntent payment = request == null || request.gatewayReference() == null
				? null
				: payments.get(request.gatewayReference());
		if (payment == null) {
			return new RefundResult(request == null ? null : request.gatewayReference(), null,
					RefundStatus.FAILED, request == null ? null : request.amount(), "UNKNOWN_PAYMENT");
		}
		if (request.amount() == null || request.amount().signum() <= 0) {
			return new RefundResult(payment.gatewayReference(), null, RefundStatus.FAILED,
					request.amount(), "INVALID_AMOUNT");
		}
		if (request.amount().compareTo(payment.amount()) > 0) {
			return new RefundResult(payment.gatewayReference(), null, RefundStatus.FAILED,
					request.amount(), "AMOUNT_EXCEEDS_PAYMENT");
		}
		payments.put(payment.gatewayReference(), new PaymentIntent(
				payment.gatewayReference(), payment.invoiceId(), payment.amount(), payment.currency(),
				PaymentStatus.REFUNDED, payment.createdAt()));
		return new RefundResult(payment.gatewayReference(), "dummy_refund_" + UUID.randomUUID(),
				RefundStatus.SUCCEEDED, request.amount(), null);
	}
}
