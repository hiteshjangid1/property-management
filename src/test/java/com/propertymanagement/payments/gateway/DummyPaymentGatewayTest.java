package com.propertymanagement.payments.gateway;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DummyPaymentGatewayTest {

	private final DummyPaymentGateway gateway = new DummyPaymentGateway();

	@Test
	void createsASuccessfulPaymentThatCanBeLookedUp() {
		PaymentGateway.PaymentIntent intent = gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), new BigDecimal("25000.00"), "INR", "Rent for November"));

		assertThat(intent.gatewayReference()).startsWith("dummy_pay_");
		assertThat(intent.status()).isEqualTo(PaymentGateway.PaymentStatus.SUCCEEDED);
		assertThat(intent.currency()).isEqualTo("INR");
		assertThat(gateway.findPayment(intent.gatewayReference())).contains(intent);
	}

	@Test
	void defaultsCurrencyToInr() {
		PaymentGateway.PaymentIntent intent = gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), new BigDecimal("100"), null, null));
		assertThat(intent.currency()).isEqualTo("INR");
	}

	@Test
	void rejectsNonPositiveAmounts() {
		assertThatThrownBy(() -> gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), BigDecimal.ZERO, "INR", null)))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), new BigDecimal("-1"), "INR", null)))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void refundsAFullPayment() {
		PaymentGateway.PaymentIntent intent = gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), new BigDecimal("25000.00"), "INR", "Rent"));

		PaymentGateway.RefundResult refund = gateway.refund(new PaymentGateway.RefundRequest(
				intent.gatewayReference(), new BigDecimal("25000.00"), "Tenant vacated"));

		assertThat(refund.status()).isEqualTo(PaymentGateway.RefundStatus.SUCCEEDED);
		assertThat(refund.refundReference()).startsWith("dummy_refund_");
		assertThat(gateway.findPayment(intent.gatewayReference()).orElseThrow().status())
				.isEqualTo(PaymentGateway.PaymentStatus.REFUNDED);
	}

	@Test
	void rejectsRefundLargerThanThePayment() {
		PaymentGateway.PaymentIntent intent = gateway.createPayment(new PaymentGateway.PaymentRequest(
				UUID.randomUUID(), new BigDecimal("1000.00"), "INR", "Rent"));

		PaymentGateway.RefundResult refund = gateway.refund(new PaymentGateway.RefundRequest(
				intent.gatewayReference(), new BigDecimal("1000.01"), "Too much"));

		assertThat(refund.status()).isEqualTo(PaymentGateway.RefundStatus.FAILED);
		assertThat(refund.failureReason()).isEqualTo("AMOUNT_EXCEEDS_PAYMENT");
	}

	@Test
	void rejectsUnknownPaymentReference() {
		PaymentGateway.RefundResult refund = gateway.refund(new PaymentGateway.RefundRequest(
				"dummy_pay_missing", new BigDecimal("10.00"), "Unknown"));

		assertThat(refund.status()).isEqualTo(PaymentGateway.RefundStatus.FAILED);
		assertThat(refund.failureReason()).isEqualTo("UNKNOWN_PAYMENT");
	}

	@Test
	void unknownReferencesAreNotReturned() {
		assertThat(gateway.findPayment("nope")).isEmpty();
		assertThat(gateway.findPayment(null)).isEmpty();
	}
}
