package com.propertymanagement.payments.gateway;

import com.propertymanagement.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GatewayWebhookIntegrationTest extends AbstractIntegrationTest {

	private static final String SECRET = "test-webhook-secret";
	private static final String PAYLOAD = """
			{"event":"payment.captured","payload":{"payment":{"entity":{"id":"pay_ABC123"}}}}
			""";

	@Test
	void signedWebhookIsAcceptedRecordedAndReconciled() throws Exception {
		String signature = GatewayWebhookService.hmacHex(SECRET, PAYLOAD);

		JsonNode accepted = body(mvc.perform(post("/api/v1/webhooks/gateway/razorpay")
						.contentType(MediaType.APPLICATION_JSON)
						.header("X-Razorpay-Signature", signature)
						.header("X-Razorpay-Event-Id", "evt_1")
						.content(PAYLOAD))
				.andExpect(status().isAccepted())
				.andReturn());
		assertThat(accepted.get("provider").asText()).isEqualTo("razorpay");
		assertThat(accepted.get("eventType").asText()).isEqualTo("payment.captured");
		assertThat(accepted.get("gatewayReference").asText()).isEqualTo("pay_ABC123");
		assertThat(accepted.get("status").asText()).isEqualTo("RECEIVED");
		String eventId = accepted.get("id").asText();

		JsonNode duplicate = body(mvc.perform(post("/api/v1/webhooks/gateway/razorpay")
						.contentType(MediaType.APPLICATION_JSON)
						.header("X-Razorpay-Signature", signature)
						.header("X-Razorpay-Event-Id", "evt_1")
						.content(PAYLOAD))
				.andExpect(status().isAccepted())
				.andReturn());
		assertThat(duplicate.get("id").asText()).isEqualTo(eventId);

		String admin = loginAdmin();
		JsonNode events = body(mvc.perform(get("/api/v1/gateway-events")
						.param("status", "RECEIVED")
						.header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(events.size()).isEqualTo(1);

		JsonNode reconciled = body(mvc.perform(post("/api/v1/gateway-events/" + eventId + "/reconcile")
						.header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(Map.of("note", "Matched to receipt R-1"))))
				.andExpect(status().isOk())
				.andReturn());
		assertThat(reconciled.get("status").asText()).isEqualTo("RECONCILED");
		assertThat(reconciled.get("note").asText()).isEqualTo("Matched to receipt R-1");
		assertThat(reconciled.get("reconciledAt").isNull()).isFalse();
	}

	@Test
	void unsignedOrTamperedWebhookIsRejected() throws Exception {
		mvc.perform(post("/api/v1/webhooks/gateway/razorpay")
						.contentType(MediaType.APPLICATION_JSON)
						.content(PAYLOAD))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_SIGNATURE"));

		mvc.perform(post("/api/v1/webhooks/gateway/razorpay")
						.contentType(MediaType.APPLICATION_JSON)
						.header("X-Razorpay-Signature", GatewayWebhookService.hmacHex(SECRET, PAYLOAD))
						.content(PAYLOAD.replace("pay_ABC123", "pay_TAMPERED")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_SIGNATURE"));
	}

	@Test
	void unknownProviderIsRejected() throws Exception {
		mvc.perform(post("/api/v1/webhooks/gateway/stripe")
						.contentType(MediaType.APPLICATION_JSON)
						.header("X-Razorpay-Signature", GatewayWebhookService.hmacHex(SECRET, PAYLOAD))
						.content(PAYLOAD))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_GATEWAY"));
	}

	private JsonNode body(MvcResult result) throws Exception {
		return json.readTree(result.getResponse().getContentAsString());
	}
}
